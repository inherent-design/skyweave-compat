package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import com.b1n_ry.yigd.block.entity.GraveBlockEntity;
import com.b1n_ry.yigd.components.GraveComponent;
import com.b1n_ry.yigd.data.DeathInfoManager;
import com.b1n_ry.yigd.data.GraveStatus;
import design.inherent.skyweaveprison.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;

/** Original death, respawn, physical YiGD claim, and subsequent native prison return. */
final class PrisonGraveJourney {
    private final Minecraft mc;
    private final ConstructionChecks.AccessCheck access;
    private final Path output;
    private final BlockPos origin;
    private final GameType mode;
    private final int xpBefore;
    private final JsonObject checks=new JsonObject();
    private final ItemStack sword=new ItemStack(Items.DIAMOND_SWORD), boots=new ItemStack(Items.IRON_BOOTS),box=new ItemStack(Items.SHULKER_BOX);
    private GraveComponent grave;
    private int phase,ticks,frames,backupsBefore,storedXp;
    private long since;
    private boolean captured;
    PrisonGraveJourney(Minecraft mc,ConstructionChecks.AccessCheck access,Path output)throws Exception{
        this.mc=mc;this.access=access;this.output=output;
        origin=server(()->actor().blockPosition());mode=server(()->actor().gameMode.getGameModeForPlayer());xpBefore=server(()->actor().totalExperience);
        sword.setDamageValue(31);sword.set(DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Prison recovery sword"));
        box.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(List.of(new ItemStack(Items.BREAD,3),new ItemStack(Items.IRON_INGOT,5))));
        server(()->{var p=actor();var policy=com.b1n_ry.yigd.config.YigdConfig.getConfig();
            checks.addProperty("nativeNoRandomLossPolicy",!policy.inventoryConfig.itemLoss.enabled);
            checks.addProperty("nativeLastGroundAndVoidPolicy",policy.graveConfig.generateOnLastGroundPos&&policy.graveConfig.generateGraveInVoid);
            if(policy.inventoryConfig.itemLoss.enabled)throw new IllegalStateException("Native random item loss differs from selected policy");
            var history=DeathInfoManager.INSTANCE.getBackupData(new ResolvableProfile(p.getGameProfile()));backupsBefore=history==null?0:history.size();
            if(history!=null&&history.stream().anyMatch(g->g.getStatus()!=GraveStatus.CLAIMED))throw new IllegalStateException("Existing unclaimed grave requires explicit recovery before another death");
            if(!p.getInventory().isEmpty()||!p.isAlive())throw new IllegalStateException("Grave baseline has foreign custody");return null;});
        command("prison enter");
    }
    JsonObject tick(JsonObject row)throws Exception{
        access.check();ticks++;row.add("checks",checks);row.addProperty("gravePhase",phase);
        if(phase==0){
            if(!bothPrison())return null;
            server(()->{var p=actor();p.setGameMode(GameType.SURVIVAL);BlockPos deathAt=null;
                for(var at:List.of(new BlockPos(80,81,80),new BlockPos(84,81,80),new BlockPos(80,81,84),new BlockPos(84,81,84)))
                    if(p.serverLevel().getBlockState(at).isAir()&&PrisonServer.safe(p.serverLevel(),p,at)){deathAt=at;break;}
                if(deathAt==null)throw new IllegalStateException("Owned courtyard death points are occupied; no overwrite selected");
                p.teleportTo(deathAt.getX()+.5,deathAt.getY(),deathAt.getZ()+.5);
                p.getInventory().setItem(9,sword.copy());p.getInventory().setItem(11,box.copy());p.getInventory().armor.set(0,boots.copy());p.giveExperiencePoints(280);p.inventoryMenu.sendAllDataToRemote();since=p.serverLevel().getGameTime();return null;});phase=1;ticks=0;return null;
        }
        if(phase==1){
            if(server(()->actor().serverLevel().getGameTime())-since<40)return null;
            server(()->{var p=actor();if(!p.onGround()||!PrisonServer.safe(p.serverLevel(),p,p.blockPosition()))throw new IllegalStateException("Native grave actor lacks safe actual prison support");
                row.addProperty("nativeDeathPosition",p.position().toString());row.addProperty("originalDeathXp",p.totalExperience);
                if(!gearMatches(p))throw new IllegalStateException("Initial native grave gear did not match");
                p.hurt(p.damageSources().genericKill(),Float.MAX_VALUE);return null;});phase=2;ticks=0;return null;
        }
        if(phase==2){
            grave=server(()->{var list=DeathInfoManager.INSTANCE.getBackupData(new ResolvableProfile(actor().getGameProfile()));return list!=null&&list.size()>backupsBefore?list.getLast():null;});
            if(grave==null){if(ticks>200)throw new IllegalStateException("Original death produced no native grave backup");return null;}
            if(!(mc.screen instanceof DeathScreen))return null;
            checks.addProperty("originalDeathProducedGrave",true);storedXp=grave.getExpComponent().getStoredXp();
            row.addProperty("graveId",grave.getGraveId().toString());row.addProperty("gravePosition",grave.getPos().toShortString());row.addProperty("nativeStoredXp",storedXp);
            checks.addProperty("physicalGraveInPrison",server(()->{var level=actor().server.getLevel(PrisonContent.DIMENSION);return level.getBlockEntity(grave.getPos()) instanceof GraveBlockEntity be&&be.getGraveId().equals(grave.getGraveId());}));
            mc.player.respawn();phase=3;ticks=0;return null;
        }
        if(phase==3){
            if(mc.screen!=null||!mc.player.isAlive()||!server(()->actor().isAlive()))return null;
            checks.addProperty("nativeRespawnAlive",true);row.addProperty("respawnDimension",mc.level.dimension().location().toString());
            if(!bothPrison())command("prison enter");phase=4;ticks=0;return null;
        }
        if(phase==4){
            if(!bothPrison())return null;
            server(()->{var p=actor();var pos=grave.getPos();if(!(p.serverLevel().getBlockEntity(pos) instanceof GraveBlockEntity be)||!be.getGraveId().equals(grave.getGraveId()))throw new IllegalStateException("Original physical grave identity changed");
                p.teleportTo(pos.getX()+.5,pos.getY(),pos.getZ()+2.5);
                int empty=-1;for(int i=0;i<9;i++)if(p.getInventory().getItem(i).isEmpty()){empty=i;break;}if(empty<0)throw new IllegalStateException("No empty native claim hand available");
                p.getInventory().selected=empty;p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(empty));return null;});phase=5;ticks=0;return null;
        }
        if(phase==5){
            if(ticks<15||mc.screen!=null||!mc.player.getMainHandItem().isEmpty()||!captured)return null;
            var at=grave.getPos();mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(at),Direction.SOUTH,at,false));phase=6;ticks=0;return null;
        }
        if(phase==6){
            if(server(()->grave.getStatus())!=GraveStatus.CLAIMED){if(ticks>200)throw new IllegalStateException("Native physical grave claim did not complete; status="+grave.getStatus());return null;}
            if(!server(()->gearMatches(actor()))){if(ticks>200)throw new IllegalStateException("Claimed native grave gear differs: "+server(()->actor().getInventory().save(new net.minecraft.nbt.ListTag()).toString()));return null;}
            server(()->{var p=actor();checks.addProperty("nativeGraveClaimed",grave.getStatus()==GraveStatus.CLAIMED);checks.addProperty("ownedGearAndNestedContentsRestored",gearMatches(p));
                checks.addProperty("nativeXpRestored",p.totalExperience==storedXp);row.addProperty("claimedXp",p.totalExperience);
                var before=p.getInventory().save(new net.minecraft.nbt.ListTag());int xp=p.totalExperience;
                var repeat=grave.claim(p,p.serverLevel(),Blocks.AIR.defaultBlockState(),grave.getPos(),ItemStack.EMPTY);
                checks.addProperty("repeatClaimRefusedWithoutMutation",repeat==net.minecraft.world.InteractionResult.FAIL&&before.equals(p.getInventory().save(new net.minecraft.nbt.ListTag()))&&p.totalExperience==xp);
                checks.addProperty("noOwnedGearDrops",p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(grave.getPos()).inflate(12)).stream().noneMatch(i->i.getItem().is(Items.DIAMOND_SWORD)||i.getItem().is(Items.SHULKER_BOX)||i.getItem().is(Items.IRON_BOOTS)));
                row.addProperty("historicalBackupRetained",!grave.getInventoryComponent().isEmpty());return null;});
            command("prison test return "+origin.getX()+" "+origin.getY()+" "+origin.getZ());phase=7;ticks=0;return null;
        }
        if(phase==7){
            if(!bothOverworld())return null;
            checks.addProperty("restoredGearSurvivedReturn",server(()->gearMatches(actor())&&actor().blockPosition().equals(origin)&&actor().isAlive()));
            row.addProperty("postClaimInventory",server(()->actor().getInventory().save(new net.minecraft.nbt.ListTag()).toString()));return checks;
        }
        throw new IllegalStateException("Unknown grave phase");
    }
    void renderFrame()throws Exception{
        if(phase!=5||ticks<15||captured||mc.screen!=null||mc.getOverlay()!=null||!mc.isWindowActive())return;
        mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,Vec3.atCenterOf(grave.getPos()));
        if(++frames<8)return;
        if(ConstructionSurfaceProbe.capture(mc,output.resolve("prison-grave/physical/frame.jpg")))captured=true;
    }
    void reset(){var p=actor();if(!p.isAlive()||!p.serverLevel().dimension().equals(Level.OVERWORLD)||grave.getStatus()!=GraveStatus.CLAIMED||!gearMatches(p))throw new IllegalStateException("Grave custody is incomplete; refusing fixture cleanup");
        p.getInventory().clearContent();p.inventoryMenu.setCarried(ItemStack.EMPTY);p.giveExperiencePoints(xpBefore-p.totalExperience);p.setGameMode(mode);p.inventoryMenu.sendAllDataToRemote();}
    private boolean gearMatches(ServerPlayer p){return ItemStack.matches(sword,p.getInventory().getItem(9))&&ItemStack.matches(box,p.getInventory().getItem(11))&&ItemStack.matches(boots,p.getInventory().armor.get(0))&&p.getInventory().countItem(Items.DIAMOND_SWORD)==1&&p.getInventory().countItem(Items.SHULKER_BOX)==1&&p.getInventory().countItem(Items.IRON_BOOTS)==1;}
    private boolean bothPrison()throws Exception{return mc.level.dimension().equals(PrisonContent.DIMENSION)&&server(()->actor().serverLevel().dimension().equals(PrisonContent.DIMENSION));}
    private boolean bothOverworld()throws Exception{return mc.level.dimension().equals(Level.OVERWORLD)&&server(()->actor().serverLevel().dimension().equals(Level.OVERWORLD));}
    private void command(String c)throws Exception{server(()->{var p=actor();var value=new java.util.concurrent.atomic.AtomicInteger(-1);p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(c.startsWith("prison test return ")?3:2).withCallback((ok,n)->value.set(ok?n:0)),c);if(value.get()!=1)throw new IllegalStateException("Native grave journey action refused: "+c);return null;});}
    private ServerPlayer actor(){return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());}
    private <T>T server(Supplier<T> work)throws Exception{return mc.getSingleplayerServer().submit(work::get).get(30,TimeUnit.SECONDS);}
}
