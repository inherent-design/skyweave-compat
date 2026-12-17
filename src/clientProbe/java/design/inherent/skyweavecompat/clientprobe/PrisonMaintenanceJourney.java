package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import com.mojang.authlib.GameProfile;
import design.inherent.skyweaveprison.*;
import design.inherent.skyweaveprison.state.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;

/** Scoped original authoring, client appearance, collision and optional-provider boundary checks. */
final class PrisonMaintenanceJourney {
    private final Minecraft mc;
    private final ConstructionChiselJourney.AccessCheck access;
    private final String kind;
    private final Path output;
    private final BlockPos origin;
    private final JsonObject checks=new JsonObject();
    private final GameType mode;
    private int phase,ticks,frames,regionPrepared;
    private boolean captured;
    private long walkStart;
    private int explosionBefore=-1,explosionAfter=-1;
    private NodeLedger.Personal originalPersonal;
    private static final String C="skyweave_test:c";
    PrisonMaintenanceJourney(Minecraft mc,ConstructionChiselJourney.AccessCheck access,Path output,String kind)throws Exception{
        this.mc=mc;this.access=access;this.output=output;this.kind=kind;
        origin=server(()->actor().blockPosition());mode=server(()->actor().gameMode.getGameModeForPlayer());
        if(kind.equals("prison_protection")){
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate e)->{if(e.getLevel().dimension().equals(PrisonContent.DIMENSION))explosionBefore=e.getAffectedBlocks().size();});
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate e)->{if(e.getLevel().dimension().equals(PrisonContent.DIMENSION))explosionAfter=e.getAffectedBlocks().size();});
            server(()->{
            var p=actor();var level=p.serverLevel();var at=p.blockPosition().above(4);
            if(!level.getBlockState(at).isAir()||level.getBlockEntity(at)!=null)throw new IllegalStateException("Outside native assembly control space is occupied");
            var control=Blocks.IRON_BLOCK.defaultBlockState();level.setBlockAndUpdate(at,control);
            try{
                checks.addProperty("outsideCreateMovementControl",com.simibubi.create.api.contraption.BlockMovementChecks.isMovementAllowed(control,level,at));
                var result=dev.ryanhcode.sable.api.SubLevelAssemblyHelper.gatherConnectedBlocks(at,level,2,(a,b,c,d,e)->false);
                checks.addProperty("outsideSableGatherControl",result.blocks().contains(at));
            }finally{if(!level.getBlockState(at).equals(control))throw new IllegalStateException("Native assembly query changed control block; inspect before restoring");level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());}
            checks.addProperty("outsideControlBlockRestored",level.getBlockState(at).isAir());return null;
        });}
        command("prison enter");
    }
    JsonObject tick(JsonObject row)throws Exception{
        access.check();ticks++;row.add("checks",checks);row.addProperty("maintenancePhase",phase);
        if(phase==0){if(!bothPrison())return null;
            if(kind.equals("prison_authoring")){
                server(()->{authoring();return null;});
                originalPersonal=server(()->PrisonData.get(actor().server).ledger().state(actor().getUUID(),C));
                command("prison node state "+C+" "+mc.player.getGameProfile().getName()+" true true false");
                phase=1;ticks=0;return null;
            }
            if(kind.equals("prison_region")){
                row.addProperty("explicitRegionChunkBudget",64);row.addProperty("preparedRegionChunks",regionPrepared);
                if(regionPrepared<64){int cx=regionPrepared%8,cz=regionPrepared/8;server(()->{actor().serverLevel().getChunk(cx,cz);return null;});regionPrepared++;return null;}
                checks.addProperty("all64NativeCellsReachCourtyard",server(this::regionConnected));
                server(()->{actor().teleportTo(actor().serverLevel(),3.5,81,72.5,90,0);return null;});
                phase=4;ticks=0;return null;
            }
            if(kind.equals("prison_protection")){
                server(()->{var p=actor();var level=p.serverLevel();var at=new BlockPos(72,80,72);
                    checks.addProperty("nativeCarryOnPickupRefused",!carryAllowed(p));
                    checks.addProperty("nativeCreateMovementRefused",!com.simibubi.create.api.contraption.BlockMovementChecks.isMovementAllowed(level.getBlockState(at),level,at));
                    var gather=dev.ryanhcode.sable.api.SubLevelAssemblyHelper.gatherConnectedBlocks(at,level,2,(a,b,c,d,e)->false);
                    checks.addProperty("nativeSableGatherRefused",gather.blocks().isEmpty()&&gather.assemblyState()==dev.ryanhcode.sable.api.SubLevelAssemblyHelper.GatherResult.State.NO_BLOCKS);
                    var blastFloor=new BlockPos(84,80,84);var floor=level.getBlockState(blastFloor);level.explode(null,84.5,81,84.5,4,false,Level.ExplosionInteraction.TNT);
                    checks.addProperty("nativeExplosionHadAffectedBlocks",explosionBefore>0);
                    checks.addProperty("nativeExplosionRemovedAffectedBlocks",explosionAfter==0);
                    checks.addProperty("nativeExplosionKeptFloor",floor.equals(level.getBlockState(blastFloor)));return null;
                });
                returnHome();return null;
            }
            throw new IllegalStateException("Unknown prison maintenance case");
        }
        if(phase==1){
            if(ticks<15)return null;var at=new BlockPos(74,81,70);
            int tint=mc.getBlockColors().getColor(mc.level.getBlockState(at),mc.level,at,0);
            checks.addProperty("clientInertTint",tint==0x85858f);row.addProperty("inertTint",Integer.toHexString(tint));
            if(!captured)return null;
            command("prison node state "+C+" "+mc.player.getGameProfile().getName()+" true true true");phase=2;ticks=0;captured=false;frames=0;return null;
        }
        if(phase==2){
            if(ticks<15)return null;var at=new BlockPos(74,81,70);
            int tint=mc.getBlockColors().getColor(mc.level.getBlockState(at),mc.level,at,0);
            checks.addProperty("clientAwakenedTint",tint==0xffffff);row.addProperty("awakenedTint",Integer.toHexString(tint));
            if(!captured)return null;
            checks.addProperty("personalStateRestored",server(()->PrisonData.get(actor().server).ledger().state(actor().getUUID(),C).equals(originalPersonal)));
            returnHome();return null;
        }
        if(phase==4){
            if(ticks<15)return null;mc.options.keyUp.setDown(true);walkStart=server(()->actor().serverLevel().getGameTime());phase=5;ticks=0;return null;
        }
        if(phase==5){
            boolean crossed=server(()->actor().getX()<-.5&&actor().serverLevel().getGameTime()>walkStart+4);
            if(!crossed){if(ticks>120)throw new IllegalStateException("Native forward movement did not cross the region doorway");return null;}
            mc.options.keyUp.setDown(false);checks.addProperty("nativeWalkAcrossNegativeRegionBoundary",mc.player.getX()<0);
            row.addProperty("boundaryServerX",server(()->actor().getX()));phase=6;ticks=0;return null;
        }
        if(phase==6){if(!captured)return null;returnHome();return null;}
        if(phase==9){if(!bothOverworld())return null;checks.addProperty("nativeSafeReturn",server(()->actor().blockPosition().equals(origin)&&PrisonServer.safe(actor().serverLevel(),actor(),origin)));return checks;}
        throw new IllegalStateException("Unknown maintenance phase");
    }
    private static boolean carryAllowed(ServerPlayer player){
        try{return (boolean)Class.forName("tschipp.carryon.common.carry.PickupHandler").getMethod("canCarryGeneral",ServerPlayer.class).invoke(null,player);}
        catch(ReflectiveOperationException e){throw new IllegalStateException("Native Carry On pickup predicate unavailable",e);}
    }
    private void authoring(){
        var p=actor();var data=PrisonData.get(p.server);var ledger=data.ledger();var original=ledger.node(C);
        var fake=net.neoforged.neoforge.common.util.FakePlayerFactory.get(p.server.overworld(),new GameProfile(UUID.fromString("4a30bf2c-6712-4ffb-97ba-e53ba7eb22fd"),"PrisonAuthor"));
        var old=original.destination();var landing=block(old.landing());p.server.overworld().getChunk(landing.getX()>>4,landing.getZ()>>4);fake.setPos(landing.getX()+.5,landing.getY(),landing.getZ()+.5);
        checks.addProperty("nativeInspectAndReverseCommands",run(p,"prison node inspect "+C)==1&&run(p,"prison node reverse "+old.cluster())==1&&run(p,"prison node reverse-target "+old.cluster()+" "+old.island())==1);
        checks.addProperty("derivedReverseMatches",ledger.reverse(old.key()).map(n->n.id().equals(C)).orElse(false));
        checks.addProperty("implicitRebindRefused",run(fake,"prison node bind "+C+" "+old.cluster())==0&&ledger.node(C).equals(original));
        fake.setPos(landing.getX()+.5,900,landing.getZ()+.5);
        checks.addProperty("unsafeAuthorDestinationRefused",run(fake,"prison node replace "+C+" "+old.cluster())==0&&ledger.node(C).equals(original));
        var alternate=ledger.node("skyweave_test:b").destination().landing();var alternatePos=block(alternate);p.server.overworld().getChunk(alternatePos.getX()>>4,alternatePos.getZ()>>4);fake.setPos(alternatePos.getX()+.5,alternatePos.getY(),alternatePos.getZ()+.5);
        checks.addProperty("explicitReplacementApplied",run(fake,"prison node replace "+C+" "+old.cluster())==1&&ledger.node(C).destination().landing().equals(alternate));
        fake.setPos(landing.getX()+.5,landing.getY(),landing.getZ()+.5);
        if(run(fake,"prison node replace "+C+" "+old.cluster())!=1)throw new IllegalStateException("Original node mapping restore refused");
        var personal=ledger.state(p.getUUID(),C);
        checks.addProperty("nativeUnbindKeepsPersonalState",run(p,"prison node unbind "+C)==1&&ledger.node(C).destination()==null&&ledger.state(p.getUUID(),C).equals(personal));
        checks.addProperty("nativeBindRestoredOriginal",run(fake,"prison node bind "+C+" "+old.cluster())==1&&ledger.node(C).equals(original));
    }
    private boolean regionConnected(){
        var level=actor().serverLevel();boolean[][] open=new boolean[128][128];
        for(int cx=0;cx<8;cx++)for(int cz=0;cz<8;cz++)if(level.getChunkSource().getChunkNow(cx,cz)==null)throw new IllegalStateException("Native region is not fully loaded; no implicit extra generation");
        for(int x=0;x<128;x++)for(int z=0;z<128;z++){
            var at=new BlockPos(x,81,z);open[x][z]=level.getBlockState(at.below()).isFaceSturdy(level,at.below(),Direction.UP)
                    &&level.noCollision(actor(),new AABB(x+.2,81,z+.2,x+.8,82.8,z+.8));
        }
        boolean[][] seen=new boolean[128][128];var queue=new ArrayDeque<BlockPos>();queue.add(new BlockPos(72,81,72));seen[72][72]=true;
        while(!queue.isEmpty()){var p=queue.removeFirst();for(var direction:Direction.Plane.HORIZONTAL){var n=p.relative(direction);int x=n.getX(),z=n.getZ();if(x>=0&&x<128&&z>=0&&z<128&&open[x][z]&&!seen[x][z]){seen[x][z]=true;queue.add(n);}}}
        for(int cx=0;cx<8;cx++)for(int cz=0;cz<8;cz++){boolean reachable=false;for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++)reachable|=seen[cx*16+8+dx][cz*16+8+dz];if(!reachable)return false;}
        return true;
    }
    void renderFrame()throws Exception{
        if((phase==1||phase==2)&&ticks<15)return;
        if(!(phase==1||phase==2||phase==6)||captured||mc.screen!=null||mc.getOverlay()!=null||!mc.isWindowActive())return;
        if(phase==1||phase==2)mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,new Vec3(74.5,81.5,70.5));
        if(++frames<8)return;
        if(ConstructionSurfaceProbe.capture(mc,output.resolve(kind+"-phase"+phase).resolve("frame.jpg")))captured=true;
    }
    void reset(){mc.options.keyUp.setDown(false);var p=actor();if(!p.serverLevel().dimension().equals(Level.OVERWORLD)||!p.isAlive()||!p.getInventory().isEmpty())throw new IllegalStateException("Maintenance actor custody not clean");p.setGameMode(mode);}
    void stopInput(){mc.options.keyUp.setDown(false);}
    private void returnHome()throws Exception{mc.options.keyUp.setDown(false);command("prison test-return "+origin.getX()+" "+origin.getY()+" "+origin.getZ());phase=9;ticks=0;}
    private static BlockPos block(NodeLedger.Position p){return new BlockPos(p.x(),p.y(),p.z());}
    private boolean bothPrison()throws Exception{return mc.level.dimension().equals(PrisonContent.DIMENSION)&&server(()->actor().serverLevel().dimension().equals(PrisonContent.DIMENSION));}
    private boolean bothOverworld()throws Exception{return mc.level.dimension().equals(Level.OVERWORLD)&&server(()->actor().serverLevel().dimension().equals(Level.OVERWORLD));}
    private void command(String c)throws Exception{server(()->{if(run(actor(),c)!=1)throw new IllegalStateException("Native action refused: "+c);return null;});}
    private static int run(ServerPlayer p,String c){var result=new java.util.concurrent.atomic.AtomicInteger(-1);p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2).withCallback((success,v)->result.set(success?v:0)),c);return result.get();}
    private ServerPlayer actor(){return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());}
    private <T>T server(Supplier<T> work)throws Exception{return mc.getSingleplayerServer().submit(work::get).get(30,TimeUnit.SECONDS);}
}
