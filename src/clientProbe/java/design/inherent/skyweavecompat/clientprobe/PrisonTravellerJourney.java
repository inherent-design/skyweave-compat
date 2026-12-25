package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import design.inherent.skyweaveprison.PrisonContent;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.Level;

/** Original request cancellation and native mounted teleport before-effect controls. */
final class PrisonTravellerJourney {
    private final Minecraft mc;
    private final ConstructionChecks.AccessCheck access;
    private final BlockPos origin;
    private final JsonObject checks=new JsonObject();
    private int phase;
    private long since;
    PrisonTravellerJourney(Minecraft mc,ConstructionChecks.AccessCheck access)throws Exception{
        this.mc=mc;this.access=access;origin=server(()->actor().blockPosition());
        server(()->{var p=actor();var level=p.serverLevel();var boat=new Boat(level,p.getX()+2,p.getY(),p.getZ());
            if(!level.addFreshEntity(boat)||!p.startRiding(boat,true))throw new IllegalStateException("Owned traveller mount setup refused");
            try{int result=run(p,"prison enter");checks.addProperty("mountedEntryRefusedWithoutDismount",result==0&&p.getVehicle()==boat&&p.serverLevel()==level);}
            finally{p.stopRiding();boat.discard();p.teleportTo(origin.getX()+.5,origin.getY(),origin.getZ()+.5);}
            checks.addProperty("firstRequestQueued",run(p,"prison enter")==1);
            checks.addProperty("repeatRequestRefused",run(p,"prison enter")==0);
            checks.addProperty("cancelAcknowledged",run(p,"prison cancel")==1);since=level.getGameTime();return null;
        });
    }
    JsonObject tick(JsonObject row)throws Exception{
        access.check();row.add("checks",checks);row.addProperty("travellerPhase",phase);
        if(phase==0){
            if(server(()->actor().serverLevel().getGameTime())-since<25)return null;
            checks.addProperty("cancelledRequestDidNotMoveActor",bothOverworld()&&server(()->actor().blockPosition().equals(origin)));
            server(()->{if(run(actor(),"prison enter")!=1)throw new IllegalStateException("Unladen entry did not queue");return null;});phase=1;return null;
        }
        if(phase==1){
            if(!bothPrison())return null;
            server(()->{var p=actor();var level=p.serverLevel();var before=p.position();var boat=new Boat(level,p.getX()+2,p.getY(),p.getZ());
                if(!level.addFreshEntity(boat)||!p.startRiding(boat,true))throw new IllegalStateException("Owned prison mount setup refused");
                boolean accepted;
                try{
                    accepted=p.teleportTo(p.server.overworld(),origin.getX()+.5,origin.getY(),origin.getZ()+.5,Set.of(),p.getYRot(),p.getXRot());
                    row.addProperty("nativeMountedTeleportBoolean",accepted);
                    checks.addProperty("directMountedCrossingRefused",!accepted&&p.serverLevel()==level);
                    checks.addProperty("directCrossingKeptMount",p.getVehicle()==boat&&boat.getPassengers().contains(p));
                    checks.addProperty("directCrossingKeptDimension",p.serverLevel()==level);
                }finally{p.stopRiding();boat.discard();if(p.serverLevel()!=level)throw new IllegalStateException("Unexpected cross-dimension effect; actor recovery required");p.teleportTo(before.x,before.y,before.z);}
                if(run(p,"prison test return "+origin.getX()+" "+origin.getY()+" "+origin.getZ())!=1)throw new IllegalStateException("Original native return after observed fixture teardown refused");return null;
            });phase=2;return null;
        }
        if(phase==2){if(!bothOverworld())return null;checks.addProperty("nativeSafeJourneyRestored",server(()->actor().blockPosition().equals(origin)&&actor().isAlive()&&actor().getInventory().isEmpty()));return checks;}
        throw new IllegalStateException("Unknown traveller phase");
    }
    void reset(){var p=actor();if(!p.isAlive()||!p.serverLevel().dimension().equals(Level.OVERWORLD)||p.isPassenger()||!p.getInventory().isEmpty())throw new IllegalStateException("Traveller fixture custody not restored");}
    private boolean bothPrison()throws Exception{return mc.level.dimension().equals(PrisonContent.DIMENSION)&&server(()->actor().serverLevel().dimension().equals(PrisonContent.DIMENSION));}
    private boolean bothOverworld()throws Exception{return mc.level.dimension().equals(Level.OVERWORLD)&&server(()->actor().serverLevel().dimension().equals(Level.OVERWORLD));}
    private static int run(ServerPlayer p,String c){var value=new java.util.concurrent.atomic.AtomicInteger(-1);p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(c.startsWith("prison test return ")?3:2).withCallback((ok,n)->value.set(ok?n:0)),c);return value.get();}
    private ServerPlayer actor(){return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());}
    private <T>T server(Supplier<T> work)throws Exception{return mc.getSingleplayerServer().submit(work::get).get(30,TimeUnit.SECONDS);}
}
