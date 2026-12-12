/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.diggydwarff.parachutist.ParachuteState;
import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.*;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Field;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import punchymoves.client.PlayerAnimationEngine;
import punchymoves.client.render.PlayerModelRoot;

/** Native remote-model context discriminator, not a flight/physics or local-camera acceptance test. */
final class AerialPoseIntake {
    private static final List<String> CASES=List.of("fall-control","umbrella-passive","umbrella-defensive","canopy-open","wing-to-canopy","ground-control");
    private static final int ID=70804100;
    private final Minecraft mc;
    private final UUID uuid;
    private final JsonArray rows=new JsonArray();
    private final String inventory;
    private final float health;
    private final int selected;
    private final Vec3 position;
    private final Field players;
    private RemotePlayer actor;
    private int index,age,total,lastSample=-1;
    private boolean finished;
    final JsonObject report=new JsonObject();

    AerialPoseIntake(Minecraft mc,String runId)throws Exception{
        this.mc=mc;uuid=UUID.nameUUIDFromBytes(("skyweave-aerial/"+runId).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        require(mc.player.isCreative()&&(mc.player.onGround()||mc.player.getAbilities().flying),"Preserve user actor: source intake requires its existing stable Creative state");
        require(!mc.player.hasEffect(net.minecraft.world.effect.MobEffects.POISON)&&mc.player.getActiveEffects().isEmpty(),"Do not borrow a user actor with ticking effects");
        for(int i=0;i<CASES.size();i++)require(mc.level.getEntity(ID+i)==null,"Declared client-only actor id occupied");
        inventory=inventory();health=mc.player.getHealth();position=mc.player.position();selected=mc.player.getInventory().selected;
        report.addProperty("viewerSelectedAtEntry",selected);
        var adapters=new JsonObject();
        for(var feature:List.of(design.inherent.skyweavecompat.Feature.MOVES_CANOPY_POSE,design.inherent.skyweavecompat.Feature.MOVES_GRAPPLE_POSE,design.inherent.skyweavecompat.Feature.MOVES_UMBRELLA_GLIDE_POSE))
            adapters.addProperty(feature.key,design.inherent.skyweavecompat.OptionalIntegrations.enabled(feature));
        report.add("actualAerialAdapters",adapters);
        players=PlayerAnimationEngine.class.getDeclaredField("PLAYERS");players.setAccessible(true);
        report.addProperty("scope","Native remote-player render/controller context snapshots, declared velocity/equipment via original entity APIs. Not local input, server flight/physics, actual grapple, final pixels, or full visual acceptance. No user inventory, mode, health, movement, world clock or block writes.");
        report.add("poses",rows);NeoForge.EVENT_BUS.addListener(this::frame);
    }
    boolean tick()throws Exception{
        if(finished)return true;
        require(++total<800,"Aerial context intake timed out");
        if(actor==null){
            if(!mc.level.hasChunkAt(new BlockPos(88,-36,40)))return false;
            actor=new RemotePlayer(mc.level,new GameProfile(uuid,"AerialFixture"));actor.setId(ID+index);
            actor.setPos(88.5,-36,40.5);actor.setOnGround(false);actor.setDeltaMovement(0,-.12,0);
            String name=CASES.get(index);
            if(name.startsWith("umbrella"))actor.setItemInHand(InteractionHand.MAIN_HAND,item("artifacts:umbrella"));
            if(name.equals("umbrella-defensive"))actor.startUsingItem(InteractionHand.MAIN_HAND);
            if(name.equals("canopy-open"))actor.setItemSlot(EquipmentSlot.CHEST,item("parachutist:parachute"));
            if(name.equals("wing-to-canopy")){actor.setItemSlot(EquipmentSlot.CHEST,item("parachutist:wingsuit"));actor.startFallFlying();}
            if(name.equals("ground-control")){actor.setPos(88.5,-60,24.5);actor.setOnGround(true);actor.setDeltaMovement(Vec3.ZERO);}
            mc.level.addEntity(actor);
            if(name.equals("canopy-open"))deploy();
            if(name.equals("umbrella-defensive"))usingMetadata();
            age=0;lastSample=-1;return false;
        }
        require(mc.level.getEntity(ID+index)==actor&&actor.getUUID().equals(uuid),"Client-only actor identity changed");
        age++;
        // Original Moves uses remote current-minus-previous positions, not getDeltaMovement.
        // These are declared kinematic pose snapshots, not a server flight simulation.
        if(!CASES.get(index).equals("ground-control"))actor.setPos(actor.getX(),actor.getY()-.12,actor.getZ());
        if(CASES.get(index).equals("wing-to-canopy")&&age==30){
            actor.setItemSlot(EquipmentSlot.CHEST,item("parachutist:parachute"));deploy();
        }
        int duration=CASES.get(index).equals("wing-to-canopy")?90:55;
        if(age<duration)return false;
        require(rows.asList().stream().anyMatch(v->v.getAsJsonObject().get("case").getAsString().equals(CASES.get(index))),"No native model/controller samples for "+CASES.get(index));
        remove();index++;
        if(index<CASES.size())return false;
        require(inventory.equals(inventory())&&mc.player.getHealth()==health&&mc.player.isCreative(),"User inventory/health/mode changed during source intake");
        report.addProperty("viewerSelectedAtExit",mc.player.getInventory().selected);
        require(mc.player.getInventory().selected==selected,"User selection changed during source intake; do not silently restore it");
        require(mc.player.position().distanceToSqr(position)<.01,"User actor moved during source intake; do not silently restore it");
        for(int i=0;i<CASES.size();i++)require(mc.level.getEntity(ID+i)==null,"Owned client actor not retired");
        report.addProperty("userInventoryHealthModePositionPreserved",true);report.addProperty("ownedClientActorRetired",true);finished=true;return true;
    }
    private void frame(RenderFrameEvent.Post event){
        if(finished||actor==null||mc.screen!=null||mc.getOverlay()!=null||age<5||age%5!=0||lastSample==actor.tickCount)return;
        try{
            require(rows.size()<128,"Aerial pose sample cap");lastSample=actor.tickCount;
            var renderer=mc.getEntityRenderDispatcher().getRenderer(actor);require(renderer instanceof PlayerRenderer,"Actual native player renderer unavailable");
            var nativeRenderer=(PlayerRenderer)renderer;
            var buffers=mc.renderBuffers().bufferSource();
            mc.getEntityRenderDispatcher().render(actor,0,0,0,0,mc.getTimer().getGameTimeDeltaPartialTick(true),new PoseStack(),buffers,0xF000F0);buffers.endBatch();
            var row=new JsonObject();row.addProperty("case",CASES.get(index));row.addProperty("actorEntityId",actor.getId());row.addProperty("age",age);row.addProperty("actorTick",actor.tickCount);row.addProperty("viewerSelected",mc.player.getInventory().selected);
            row.addProperty("onGround",actor.onGround());row.addProperty("fallFlying",actor.isFallFlying());row.addProperty("nativeWingFlying",WingsuitState.flying(actor));row.addProperty("nativeCanopy",ParachuteState.deployed(actor));row.addProperty("nativeCanopyFull",ParachuteState.fullyOpen(actor));row.addProperty("using",actor.isUsingItem());row.addProperty("verticalVelocity",actor.getDeltaMovement().y);row.addProperty("remotePositionDeltaY",actor.getY()-actor.yo);row.addProperty("fallDistance",actor.fallDistance);
            row.addProperty("nativeCanopySourcePresent",!ParachuteState.equipped(actor).isEmpty());row.addProperty("nativeCanopyInvalid",ParachuteState.invalidEnvironment(actor));
            row.addProperty("bridgeCanopy",design.inherent.skyweavecompat.client.AerialPoseContext.canopy(actor));row.addProperty("bridgeSuspended",design.inherent.skyweavecompat.client.AerialPoseContext.suspended(actor));
            var state=((Map<?,?>)players.get(null)).get(actor);require(state!=null,"Original Moves state not created by native renderer");
            for(String key:List.of("yieldingLocomotion","preferCoveredBase","nativeOwnership","poseDriven"))read(state,key,row);
            Object controller=field(state,"controller");
            for(String key:List.of("falling","elytraFlying","walking","running","projectedLandingDistance"))read(controller,key,row);
            var m=nativeRenderer.getModel();row.addProperty("rightArmPose",m.rightArmPose.name());row.addProperty("leftArmPose",m.leftArmPose.name());
            row.add("root",part(PlayerModelRoot.root(m)));row.add("head",part(m.head));row.add("body",part(m.body));row.add("rightArm",part(m.rightArm));row.add("leftArm",part(m.leftArm));row.add("rightLeg",part(m.rightLeg));row.add("leftLeg",part(m.leftLeg));rows.add(row);
        }catch(Exception e){report.addProperty("error",e.toString());remove();finished=true;}
    }
    void abort(){remove();finished=true;}
    private void deploy(){
        // The installed equipment adapter consumes a tracked source, not a bare chest stack.
        // Use its original decoded client-payload route; do not seed the owner's backing field.
        mc.getConnection().handleCustomPayload(new net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket(
                new design.inherent.skyweavecompat.parachutist.CanopySourcePacket(actor.getId(),actor.getUUID(),mc.level.dimension().location(),item("parachutist:parachute"))));
        ParachuteState.applyClientState(actor,true,0);
        require(!ParachuteState.equipped(actor).isEmpty(),"Original client canopy-source route did not publish the declared source");
    }
    @SuppressWarnings("unchecked")
    private void usingMetadata()throws Exception{
        var field=net.minecraft.world.entity.LivingEntity.class.getDeclaredField("DATA_LIVING_ENTITY_FLAGS");field.setAccessible(true);
        var accessor=(net.minecraft.network.syncher.EntityDataAccessor<Byte>)field.get(null);
        mc.getConnection().handleSetEntityData(new net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket(actor.getId(),List.of(net.minecraft.network.syncher.SynchedEntityData.DataValue.create(accessor,(byte)1))));
    }
    private void remove(){if(actor!=null&&mc.level.getEntity(actor.getId())==actor)mc.level.removeEntity(actor.getId(),Entity.RemovalReason.DISCARDED);actor=null;}
    private String inventory(){var out=new JsonArray();for(int i=0;i<mc.player.getInventory().getContainerSize();i++)out.add(mc.player.getInventory().getItem(i).saveOptional(mc.level.registryAccess()).toString());return out.toString();}
    private static ItemStack item(String id){var key=ResourceLocation.parse(id);require(BuiltInRegistries.ITEM.containsKey(key),"Missing native fixture item "+id);return BuiltInRegistries.ITEM.get(key).getDefaultInstance();}
    private static Object field(Object owner,String name)throws Exception{var f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);}
    private static void read(Object owner,String name,JsonObject row)throws Exception{try{row.addProperty(name,String.valueOf(field(owner,name)));}catch(NoSuchFieldException unavailable){row.addProperty(name,"FIELD_ABSENT");}}
    private static JsonArray part(ModelPart p){var a=new JsonArray();for(float v:new float[]{p.x,p.y,p.z,p.xRot,p.yRot,p.zRot}){require(Float.isFinite(v),"Nonfinite native pose");a.add(v);}return a;}
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException(message);}
}
