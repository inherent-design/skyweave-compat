/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Original charge/release and native hotbar interruption; observations never supply a pose. */
public final class FishingChargeReview {
    private static FishingChargeReview active;
    final JsonObject report = new JsonObject();
    private final Minecraft mc;
    private final LanternPhysicsReview.Access access;
    private final Path output;
    private final int floor;
    private final JsonArray cases = new JsonArray();
    private final Set<String> sampled = new HashSet<>();
    private final Set<UUID> identities = new HashSet<>();
    private CompletableFuture<Void> pending;
    private JsonObject row;
    private JsonArray serverSamples, clientSamples, draws;
    private ItemStack issued;
    private Vec3 position;
    private float yaw, pitch, health;
    private int xp, selected, uses, phase, age, ticks, index;
    private CameraType camera;
    private boolean done, ownsInput;
    private final int[] holds = {8, 40, 8};

    FishingChargeReview(Minecraft mc, int floor, LanternPhysicsReview.Access access, Path output) {
        this.mc=mc;this.floor=floor;this.access=access;this.output=output;
        require(active==null,"Another fishing-charge observer is active");
        require(Boolean.getBoolean("skyweave_compat.probe.fishingCharge"),"Charge renderer witness admission flag missing before actions");
        require(net.neoforged.fml.ModList.get().getModContainerById("handson_fishing")
                .map(m->m.getModInfo().getVersion().toString().equals("1.1.3")).orElse(false),"Charge review requires Fishing1.1.3");
        report.addProperty("scope","Original startUseItem/held key/releaseUsingItem, native server tackle and original first-person CastMotion/RodHands callbacks. Short8-long40-short8. No OS input, natural catch, held-fish, third-person, shader or remote claim. Unpaid unbaited rod retired only by full component equality after native hotbar interruption.");
        report.add("cases",cases); active=this;
    }

    boolean tick() throws Exception {
        if(done)return true;access.check();require(++ticks<1400,"Charge review exceeded tick bound; preserve fixture");
        if(pending!=null){if(!pending.isDone())return false;pending.join();pending=null;}
        if(phase==0){
            require(!mc.options.keyUse.isDown()&&!mc.player.isUsingItem(),"Charge review refuses existing Use");
            report.addProperty("nativeClientExtension",net.neoforged.neoforge.client.extensions.common.IClientItemExtensions.of(item("handson_fishing:rod")).getClass().getName());
            position=mc.player.position();yaw=mc.player.getYRot();pitch=mc.player.getXRot();camera=mc.options.getCameraType();
            selected=mc.player.getInventory().selected;
            var prior=new JsonObject();prior.addProperty("position",position.toString());prior.addProperty("yaw",yaw);prior.addProperty("pitch",pitch);prior.addProperty("selected",selected);prior.addProperty("camera",camera.toString());report.add("prior",prior);
            pending=server(()->{empty();quiet();require(AnglerLink.of(actor())==null,"Preexisting native tackle");health=actor().getHealth();xp=actor().totalExperience;});
            mc.options.setCameraType(CameraType.FIRST_PERSON);phase=1;age=0;return false;
        }
        if(phase==1){
            if(index==holds.length){
                pending=server(()->{empty();quiet();require(actor().getHealth()==health&&actor().totalExperience==xp,"Charge actor health/XP changed");actor().connection.teleport(position.x,position.y,position.z,yaw,pitch);actor().getInventory().selected=selected;actor().inventoryMenu.broadcastChanges();});
                mc.player.getInventory().selected=selected;mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(selected));mc.options.setCameraType(camera);phase=7;age=0;return false;
            }
            row=new JsonObject();row.addProperty("ordinal",index);row.addProperty("declaredHoldClientTicks",holds[index]);cases.add(row);
            serverSamples=new JsonArray();clientSamples=new JsonArray();draws=new JsonArray();sampled.clear();identities.clear();
            row.add("serverSamples",serverSamples);row.add("clientSamples",clientSamples);row.add("nativeDraws",draws);
            pending=server(()->{empty();quiet();require(AnglerLink.of(actor())==null,"Previous native tackle retained");issued=item("handson_fishing:rod");RodData.setReel(issued,item("handson_fishing:wooden_reel"));var slots=RodTackle.slots(issued);slots.setStackInSlot(RodTackle.HOOK,item("handson_fishing:iron_hook"));slots.setStackInSlot(RodTackle.LINE,new ItemStack(Items.STRING));slots.setStackInSlot(RodTackle.BOBBER,item("handson_fishing:cork_float"));require(RodData.missing(issued)==null,"Unbaited rod is not natively valid");actor().getInventory().selected=0;actor().getInventory().setItem(0,issued);actor().inventoryMenu.broadcastChanges();actor().connection.teleport(.5,floor+1,8.65,0,-15);uses=actor().getStats().getValue(Stats.ITEM_USED.get(issued.getItem()));row.addProperty("issuedRod",issued.save(actor().registryAccess()).toString());});
            mc.player.getInventory().selected=0;mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(0));phase=2;age=0;return false;
        }
        if(phase==2){
            require(++age<160,"Charge rod equip readiness timed out");
            if(age<40||!mc.player.getMainHandItem().is(issued.getItem())||!ItemStack.matches(mc.player.getMainHandItem(),issued)||Math.abs(mc.player.getXRot()+15)>.01)return false;
            ownsInput=true;mc.options.keyUse.setDown(true);var method=Minecraft.class.getDeclaredMethod("startUseItem");method.setAccessible(true);method.invoke(mc);phase=3;age=0;return false;
        }
        if(phase==3&&age>=holds[index]){releaseInput();mc.gameMode.releaseUsingItem(mc.player);phase=4;age=0;return false;}
        if(phase==4&&age>=12){require(serverSamples.asList().stream().anyMatch(v->v.getAsJsonObject().get("phase").getAsInt()==4&&!v.getAsJsonObject().get("winding").getAsBoolean()),"No native launch after release");mc.player.getInventory().selected=1;mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(1));phase=5;age=0;return false;}
        if(phase==3||phase==4){
            int currentPhase=phase,currentAge=++age;
            var sample=new JsonObject();sample.addProperty("phase",phase);sample.addProperty("age",age);sample.addProperty("using",mc.player.isUsingItem());sample.addProperty("keyUse",mc.options.keyUse.isDown());sample.addProperty("ownerMain",String.valueOf(Class.forName("punchy.api.PunchyApi").getMethod("handOwner",boolean.class).invoke(null,true)));var clientTackle=AnglerLink.of(mc.player);if(clientTackle!=null){sample.addProperty("tackleId",clientTackle.getId());sample.addProperty("winding",clientTackle.winding());sample.addProperty("launchTick",clientTackle.launchTick());}clientSamples.add(sample);
            pending=server(()->{var t=AnglerLink.of(actor());require(t!=null,"Native charge lost tackle before interruption");identities.add(t.getUUID());require(identities.size()==1,"Multiple native tackles in one charge");var s=new JsonObject();s.addProperty("phase",currentPhase);s.addProperty("age",currentAge);s.addProperty("gameTime",actor().serverLevel().getGameTime());s.addProperty("using",actor().isUsingItem());s.addProperty("state",t.state().toString());s.addProperty("winding",t.winding());s.addProperty("launchTick",t.launchTick());s.addProperty("tickCount",t.tickCount);s.addProperty("baseWindUp",t.baseWindUp());s.addProperty("uuid",t.getUUID().toString());serverSamples.add(s);require(actor().getStats().getValue(Stats.ITEM_USED.get(issued.getItem()))==uses+1,"Unexpected number of native rod use awards");if(currentPhase==3&&currentAge>2)require(t.winding()&&actor().isUsingItem()&&t.launchTick()<0,"Native launch occurred during held charge");});
            if(phase==3){
                if(age==4||age==holds[index]-1)capture("held-"+age);

            }else{
                if(age==3||age==10)capture("released-"+age);

            }
            return false;
        }
        if(phase==5){
            require(++age<100,"Native slot-switch tackle retirement timed out");
            if(AnglerLink.of(mc.player)!=null||age<12)return false;
            pending=server(()->{require(AnglerLink.of(actor())==null,"Server tackle survives native slot interruption");require(actor().getInventory().selected==1,"Server selection did not follow native packet");require(ItemStack.matches(actor().getInventory().getItem(0),issued),"Charge rod components changed; preserve inputs");for(int i=1;i<actor().getInventory().getContainerSize();i++)require(actor().getInventory().getItem(i).isEmpty(),"Unexpected charge custody");quiet();require(actor().getHealth()==health&&actor().totalExperience==xp,"Charge changed health/XP");row.addProperty("returnedRod",actor().getInventory().getItem(0).save(actor().registryAccess()).toString());row.addProperty("nativeUseAwards",actor().getStats().getValue(Stats.ITEM_USED.get(issued.getItem()))-uses);actor().getInventory().setItem(0,ItemStack.EMPTY);actor().inventoryMenu.broadcastChanges();});
            require(draws.size()>10,"Original first-person charge consumer not observed");row.addProperty("nativeInterruption",true);phase=6;age=0;return false;
        }
        if(phase==6){if(++age<12||!mc.player.getInventory().isEmpty())return false;pending=server(()->{empty();quiet();});index++;phase=1;age=0;return false;}
        if(phase==7){require(++age<120,"Charge baseline restore timed out");if(age<12||mc.player.position().distanceToSqr(position)>.001||mc.player.getInventory().selected!=selected)return false;pending=server(()->{empty();quiet();});phase=8;return false;}
        if(phase==8){report.addProperty("passed",true);done=true;close();return true;}
        throw new IllegalStateException("Unknown charge phase");
    }

    public static void pose(net.minecraft.world.entity.player.Player actor,float partial,Object value){var s=active;if(s==null||actor!=s.mc.player||s.row==null||s.phase<3||s.phase>4)return;String key="pose:"+actor.tickCount+":"+(int)(partial*2);if(!s.sampled.add(key))return;require(s.draws.size()<512,"Charge draw evidence cap");var r=s.sample("CastMotion.pose",partial);if(value==null)r.add("pose",JsonNull.INSTANCE);else{var p=new JsonObject();try{for(String name:List.of("pitch","lift","back","arm","yaw","roll")){var m=value.getClass().getDeclaredMethod(name);m.setAccessible(true);float f=(float)m.invoke(value);require(Float.isFinite(f),"Nonfinite native rod pose");p.addProperty(name,f);}}catch(ReflectiveOperationException e){throw new IllegalStateException(e);}r.add("pose",p);}s.draws.add(r);}
    public static void firstPerson(net.minecraft.client.player.LocalPlayer actor,float partial,PoseStack matrix,boolean returned){var s=active;if(s==null||actor!=s.mc.player||s.row==null||s.phase<3||s.phase>4)return;String key="matrix:"+actor.tickCount+":"+(int)(partial*2);if(!s.sampled.add(key))return;require(s.draws.size()<512,"Charge draw evidence cap");var r=s.sample("RodHands.return",partial);r.addProperty("returned",returned);var a=new JsonArray();float[] fs=matrix.last().pose().get(new float[16]);for(float f:fs){require(Float.isFinite(f),"Nonfinite original rod matrix");a.add(f);}r.add("matrix",a);s.draws.add(r);}
    private JsonObject sample(String source,float partial){var r=new JsonObject();r.addProperty("source",source);r.addProperty("phase",phase);r.addProperty("age",age);r.addProperty("actorTick",mc.player.tickCount);r.addProperty("partial",partial);r.addProperty("using",mc.player.isUsingItem());return r;}
    private void capture(String name)throws Exception{try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){int w=image.getWidth(),h=image.getHeight();require(w>0&&h>0&&w<=4096&&h<=4096,"Charge capture bound");var small=new java.awt.image.BufferedImage(640,Math.max(1,h*640/w),java.awt.image.BufferedImage.TYPE_INT_RGB);for(int y=0;y<small.getHeight();y++)for(int x=0;x<640;x++){int c=image.getPixelRGBA(x*w/640,y*h/small.getHeight());small.setRGB(x,y,(c&0xff00ff00)|((c&255)<<16)|((c>>>16)&255));}var bytes=new java.io.ByteArrayOutputStream();require(javax.imageio.ImageIO.write(small,"jpg",bytes)&&bytes.size()<128*1024,"Charge image byte bound");java.nio.file.Files.write(output.resolve("fishing-charge-"+index+"-"+name+".jpg"),bytes.toByteArray(),java.nio.file.StandardOpenOption.CREATE_NEW);}}
    private ServerPlayer actor(){var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());require(p!=null&&p.isAlive(),"Charge actor unavailable");return p;}
    private void empty(){require(actor().getInventory().isEmpty()&&actor().containerMenu==actor().inventoryMenu&&actor().containerMenu.getCarried().isEmpty(),"Charge requires empty custody");}
    private void quiet(){require(actor().serverLevel().getEntitiesOfClass(ItemEntity.class,new AABB(-10,floor,-10,20,floor+10,25)).isEmpty(),"Charge refuses nearby item drops");}
    private CompletableFuture<Void> server(LanternPhysicsReview.Access task){return CompletableFuture.runAsync(()->{try{access.check();task.check();}catch(Exception e){throw new IllegalStateException(e);}},mc.getSingleplayerServer());}
    private static ItemStack item(String id){var s=new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));require(!s.isEmpty(),"Missing native input "+id);return s;}
    private void releaseInput(){if(ownsInput){mc.options.keyUse.setDown(false);ownsInput=false;}}
    void close(){releaseInput();if(active==this)active=null;}
    private static void require(boolean condition,String message){if(!condition)throw new IllegalStateException(message);}
}
