/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.*;
import dev.simulated_team.simulated.content.blocks.rope.RopeStrandHolderBehavior;
import dev.simulated_team.simulated.content.blocks.rope.strand.server.ServerLevelRopeManager;
import dev.simulated_team.simulated.content.blocks.rope.strand.server.ServerRopeStrand;
import dev.simulated_team.simulated.content.items.rope.RopeItem.RopeItem;
import java.nio.file.*;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import top.theillusivec4.curios.api.CuriosApi;

/** Native rope journal; optional re-arm uses original stop/start, never private episode writes. */
public final class RopeSessionProbe {
    private static RopeSessionProbe active;
    private final Path root;
    private final JsonObject report = new JsonObject();
    private final JsonArray events = new JsonArray();
    private final boolean lifecycle, plunger, transfer, rearm, plungerLifecycle, restart;
    private RopePlungerSetup plungers;
    private ServerPlayer player;
    private MinecraftServer server;
    private ServerRopeStrand strand;
    private ItemStack suit, back, armor;
    private String phase = "await-join";
    private boolean finished, sawFlight, sawRide, stopped, rearmed;
    private int ticks, sequence, rideTicks, wingRideTicks, packetStarts, packetStops, startCommands, detachedTicks, detachedFlightTicks;
    private final BlockPos first = new BlockPos(0,180,5), last = new BlockPos(0,140,5);

    RopeSessionProbe() {
        try {
            root = Path.of(System.getProperty("neighbors.probe.wingsuitRoot")).toRealPath();
            var marker = JsonParser.parseString(Files.readString(root.resolve("wingsuit-client-fixture.json"))).getAsJsonObject();
            check(marker.get("owner").getAsString().equals("skyweave-wingsuit-session") && marker.get("ropeWing").getAsBoolean(), "Unowned rope fixture");
            lifecycle = marker.has("ropeLifecycle") && marker.get("ropeLifecycle").getAsBoolean();
            plunger = marker.has("ropePlunger") && marker.get("ropePlunger").getAsBoolean();
            transfer = marker.has("ropeTransfer") && marker.get("ropeTransfer").getAsBoolean();
            rearm = marker.has("ropeRearm") && marker.get("ropeRearm").getAsBoolean();
            plungerLifecycle = marker.has("plungerLifecycle") && marker.get("plungerLifecycle").getAsBoolean();
            restart = marker.has("ropeRestart") && marker.get("ropeRestart").getAsBoolean();
            check(!restart || transfer && !rearm && !plungerLifecycle,"Restart requires its separate transfer profile");
            check(!plungerLifecycle || plunger && transfer && !rearm,"Plunger lifecycle requires its separate transfer profile");
            check(!rearm || transfer,"Controlled re-arm requires the transfer profile");
            check(!plunger || !lifecycle,"Plunger baseline cannot claim the strand lifecycle kernel");
            check(!transfer || !lifecycle,"Transfer observation and strand kernel are separate profiles");
            check(marker.get("safeLanding").getAsBoolean()==(lifecycle || transfer), "Baseline must omit safe landing; lifecycle/transfer profile must select it");
            for (String id : java.util.List.of("skyweave_compat", "parachutist", "simulated", "sable", "create", "climbable_ropes")) {
                var path = net.neoforged.fml.ModList.get().getModFileById(id).getFile().getFilePath();
                String sha = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)));
                check(sha.equals(marker.getAsJsonObject("inputs").getAsJsonObject(id).get("sha256").getAsString()), "Loaded rope input differs: " + id);
            }
            report.add("marker", marker); report.add("events", events);
            report.addProperty("scope", plunger ? "Native server game-mode launcher Use twice, original linked projectiles and block collisions; client original hover/empty-hand Use/Shift plunger climb. Actual entity pair/packet/flight/wear observation, no synced-data/controller/flight writes. Not native hardware or repaired policy acceptance." : "Native static connector createRope fixture, original client hover/Use/Shift ride and actual server packet/flight/wear observation. No fake controller or flight writes; packet receipt/TTL alone is NOT attachment authority. Baseline observation, not a repaired policy or rope item acquisition proof.");
            if(plungerLifecycle)report.addProperty("scope","Original native plunger client journey followed by explicitly controlled native source API lifecycle kernel; no private adapter/controller/synced-data writes. Not additional player input, moving-host or real session replacement proof.");
            if(rearm)report.addProperty("scope","Original native rope client journey plus one controlled original server stop/start; no private episode writes, not physical Jump or packet-order proof.");
            if(restart)report.addProperty("scope","Original native rope journey with keyboard Jump detach and deliberate post-detach wing start. Passive original flight-command and rope-packet order; no direct server start/stop, controller or episode writes. Native callbacks, not hardware or other movement-owner proof.");
            active = this;
        } catch (Exception e) { throw new IllegalStateException("Rope fixture admission failed",e); }
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            check(player == null && e.getEntity() instanceof ServerPlayer, "Unexpected rope actor");
            player = (ServerPlayer)e.getEntity(); server = player.server;
            check(player.getGameProfile().getName().equals("E0WingProbe") && server.getPlayerCount()==1, "Wrong rope actor");
            report.addProperty("uuid",player.getUUID().toString()); report.addProperty("memoryConnection",player.connection.getConnection().isMemoryConnection());
            player.setGameMode(GameType.CREATIVE); player.setNoGravity(true);
            var inventory = CuriosApi.getCuriosInventory(player).orElseThrow();
            var body = inventory.getStacksHandler("body").orElseThrow().getStacks();
            var backSlots = inventory.getStacksHandler("back").orElseThrow().getStacks();
            check(body.getSlots()==1 && backSlots.getSlots()==1,"Actual native equipment capacities differ");
            check(body.insertItem(0,BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:wingsuit")).getDefaultInstance(),false).isEmpty(),"Body suit refused");
            check(backSlots.insertItem(0,BuiltInRegistries.ITEM.get(ResourceLocation.parse("travelersbackpack:standard")).getDefaultInstance(),false).isEmpty(),"Back backpack refused");
            suit=body.getStackInSlot(0); back=backSlots.getStackInSlot(0).copy();
            armor=new ItemStack(Items.IRON_CHESTPLATE);armor.setDamageValue(17);player.setItemSlot(EquipmentSlot.CHEST,armor.copy());
            player.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
            if(plunger)plungers=new RopePlungerSetup(player);
            else {
                var connector=BuiltInRegistries.BLOCK.get(ResourceLocation.parse("simulated:rope_connector"));
                check(connector!=Blocks.AIR,"Native rope connector missing");
                var state=connector.defaultBlockState().setValue(BlockStateProperties.FACING,Direction.NORTH);
                player.serverLevel().setBlock(first,state,3);player.serverLevel().setBlock(last,state,3);
            }
            for(int x=-4;x<=4;x++)for(int z=-4;z<=9;z++)player.serverLevel().setBlock(new BlockPos(x,100,z),Blocks.STONE.defaultBlockState(),3);
            player.connection.teleport(.5,160,2.5,0,0);phase="prepare";record(plunger?"owned-projectile-targets-placed":"owned-connectors-placed");write();
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if(finished || player==null || e.getServer()!=server)return;
            try {
                check(++ticks<800,"Rope fixture deadline exceeded");
                check(player==player.connection.player && player.serverLevel()==server.overworld() && server.getPlayerCount()==1,"Rope actor/level changed");
                check(WingsuitState.equipped(player)==suit,"Native Body source replaced");
                check(ItemStack.matches(armor,player.getItemBySlot(EquipmentSlot.CHEST)) && ItemStack.matches(back,CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("back").orElseThrow().getStacks().getStackInSlot(0)),"Foreign equipment changed");
                if(phase.equals("prepare") && ticks>=20) {
                    if(plunger) {
                        if(plungers.tick()) {
                            player.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
                            report.addProperty("ropeUuid",plungers.first().getUUID().toString());
                            report.addProperty("otherPlungerUuid",plungers.second().getUUID().toString());
                            report.addProperty("originalLauncherUses",2);
                            report.addProperty("createdUnplungedThenNativeCollision",true);
                            phase="ready";record("original-launcher-pair-plunged");
                        }
                    } else {
                        var a=RopeItem.getRopeHolder(player.serverLevel(),first);var b=RopeItem.getRopeHolder(player.serverLevel(),last);
                        if(a!=null && b!=null) {
                            check(a.createRope(b,false),"Original native createRope refused static connectors");
                            strand=a.getOwnedStrand();check(strand!=null && strand==b.getAttachedStrand() && strand==ServerLevelRopeManager.getOrCreate(player.serverLevel()).getStrand(strand.getUUID()),"Native created rope identity differs");
                            report.addProperty("ropeUuid",strand.getUUID().toString());phase="ready";record("original-createRope-return");
                        }
                    }
                }
                var command=root.resolve("rope-command.json");
                if(Files.isRegularFile(command)) {
                    check(Files.size(command)<2048,"Rope command bound exceeded");var request=JsonParser.parseString(Files.readString(command)).getAsJsonObject();int next=request.get("sequence").getAsInt();
                    if(next>sequence){check(next==++sequence,"Nonsequential rope request");String op=request.get("operation").getAsString();
                        if(op.equals("start")){check(phase.equals("ready"),"Rope start outside ready");player.setGameMode(GameType.SURVIVAL);player.setNoGravity(false);player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);var entry=plunger?plungers.entry():new net.minecraft.world.phys.Vec3(.5,160,2.5);player.connection.teleport(entry.x,entry.y,entry.z,0,0);phase="flight";record("native-flight-input-ready");}
                        else {check(op.equals("finish") && sawFlight && sawRide && stopped && rideTicks>=60 && packetStarts>0 && packetStops==1 && (!rearm || rearmed),"Incomplete native rope journey");if(restart)check(detachedFlightTicks>=12 && startCommands>=2,"Native post-detach wing restart incomplete");if(lifecycle)report.add("lifecycleKernel",RopeLifecycleProbe.run(player,strand));if(plungerLifecycle)report.add("plungerLifecycleKernel",PlungerLifecycleProbe.run(player,plungers.first(),plungers.second()));finished=true;phase="complete";report.addProperty("passed",true);}
                    }
                }
                if(phase.equals("flight") || phase.equals("ride") || phase.equals("detached")) {
                    boolean flying=WingsuitState.flying(player);sawFlight|=flying;
                    if(stopped){detachedTicks++;if(flying)detachedFlightTicks++;}
                    if(sawRide && !stopped){rideTicks++;if(flying)wingRideTicks++;}
                    if(rearm && !rearmed && sawRide && !stopped && rideTicks==20) {
                        check(!plunger || plungers.valid(plungers.first().getUUID()),"Re-arm native pair expired");
                        var owner=(design.inherent.skyweavecompat.parachutist.WingsuitLanding.Owner)player;
                        var before=owner.skyweave$flightEpisode();
                        record("controlled-rearm-before");
                        player.stopFallFlying();
                        record("controlled-rearm-original-stop-return");
                        boolean accepted=player.tryToStartFallFlying();
                        var row=record("controlled-rearm-original-start-return");
                        row.addProperty("accepted",accepted);
                        row.addProperty("newEpisode",owner.skyweave$flightEpisode()!=null && owner.skyweave$flightEpisode()!=before);
                        row.addProperty("privateEpisodeWrites",false);
                        rearmed=true;
                    }
                    record("native-server-sample");
                }
                write();
            }catch(Throwable t){t.printStackTrace();finished=true;phase="failed";report.addProperty("passed",false);report.addProperty("error",t.toString());write();}
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e)->{if(e.getServer()==server){report.addProperty("nativeServerStopping",true);write();active=null;}});
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e)->{
            if(e.getEntity()!=player)return;
            report.addProperty("nativeLogoutObserved",true);
            if(!finished){finished=true;phase="failed";report.addProperty("passed",false);if(!report.has("error"))report.addProperty("error","Client disconnected before native rope completion");}
            write();
        });
    }
    public static void packet(ServerPlayer actor,UUID id,boolean stop,boolean after){
        var self=active;if(self==null || actor!=self.player || self.finished)return;
        check(actor.server.isSameThread(),"Native rope callback not on server thread");
        check(self.plunger ? self.plungers.valid(id) : self.strand!=null && id.equals(self.strand.getUUID()) && ServerLevelRopeManager.getOrCreate(actor.serverLevel()).getStrand(id)==self.strand,"Native rope packet names a foreign/missing rope or plunger pair");
        if(after){if(stop){self.packetStops++;self.stopped=true;self.phase="detached";}else{self.packetStarts++;self.sawRide=true;self.phase="ride";}}
        var row=self.record(after?"native-rope-packet-return":"native-rope-packet-head");row.addProperty("ropeUuid",id.toString());row.addProperty("stop",stop);
    }
    public static void flightCommand(ServerPlayer actor,net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket packet,boolean after) {
        var self=active;
        if(self==null || !self.restart || self.finished || actor!=self.player || !actor.server.isSameThread()
                || packet.getAction()!=net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.START_FALL_FLYING)return;
        if(!after)self.startCommands++;
        var row=self.record(after?"native-flight-command-return":"native-flight-command-head");
        row.addProperty("startCommands",self.startCommands);
    }
    private JsonObject record(String operation){
        check(events.size()<4000,"Rope journal bound exceeded");var row=new JsonObject();row.addProperty("operation",operation);row.addProperty("serverTick",server.getTickCount());row.addProperty("phase",phase);row.addProperty("actorTick",player.tickCount);row.addProperty("wingFlying",WingsuitState.flying(player));row.addProperty("fallFlying",player.isFallFlying());row.addProperty("onClimbable",player.onClimbable());row.addProperty("passenger",player.isPassenger());row.addProperty("suitDamage",suit.getDamageValue());row.addProperty("sourceMatches",WingsuitState.equipped(player)==suit);row.addProperty("x",player.getX());row.addProperty("y",player.getY());row.addProperty("z",player.getZ());row.addProperty("fallDistance",player.fallDistance);row.addProperty("rideTicks",rideTicks);row.addProperty("wingRideTicks",wingRideTicks);row.addProperty("ropeOwnerLoaded",strand!=null && strand.isOwnerLoaded(player.serverLevel()));
        if(lifecycle || transfer){
            var episode=((design.inherent.skyweavecompat.parachutist.WingsuitLanding.Owner)player).skyweave$flightEpisode();
            row.addProperty("episodePresent",episode!=null);
            if(episode!=null)try{var motion=episode.getClass().getDeclaredField("motion");motion.setAccessible(true);row.addProperty("episodeMotion",motion.getBoolean(episode));}catch(Exception e){throw new IllegalStateException(e);}
        }
        if(plunger && plungers.first()!=null && plungers.second()!=null){
            row.addProperty("nativePlungerPair",plungers.valid(plungers.first().getUUID()));
            row.addProperty("plungerOwnerMatches",plungers.first().getOwner()==player && plungers.second().getOwner()==player);
            row.addProperty("nativeStrandLookupPresent",ServerLevelRopeManager.getOrCreate(player.serverLevel()).getStrand(plungers.first().getUUID())!=null);
        }
        events.add(row);return row;
    }
    private boolean startReady(){
        if(!(phase.equals("flight") || restart && phase.equals("detached")) || player.onGround() || player.mainSupportingBlockPos.isPresent())return false;
        try{var t=net.minecraft.server.network.ServerGamePacketListenerImpl.class;var f=t.getDeclaredField("awaitingPositionFromClient");f.setAccessible(true);var y=t.getDeclaredField("firstGoodY");y.setAccessible(true);return f.get(player.connection)==null && Math.abs(y.getDouble(player.connection)-player.getY())<1;}catch(Exception e){throw new IllegalStateException(e);}
    }
    private void write(){try{var state=new JsonObject();state.addProperty("phase",phase);state.addProperty("sequence",sequence);state.addProperty("nativeStartReady",player!=null && startReady());state.addProperty("rideTicks",rideTicks);state.addProperty("packetStarts",packetStarts);state.addProperty("packetStops",packetStops);if(restart){state.addProperty("serverWingFlying",WingsuitState.flying(player));state.addProperty("serverFallFlying",player.isFallFlying());state.addProperty("detachedTicks",detachedTicks);state.addProperty("detachedFlightTicks",detachedFlightTicks);state.addProperty("startCommands",startCommands);}if(strand!=null)state.addProperty("ropeUuid",strand.getUUID().toString());else if(plunger && plungers.first()!=null && plungers.second()!=null){state.addProperty("ropeUuid",plungers.first().getUUID().toString());state.addProperty("otherPlungerUuid",plungers.second().getUUID().toString());}if(report.has("error"))state.add("error",report.get("error"));var path=root.resolve("rope-state.json");Files.writeString(root.resolve("rope-state.json.tmp"),state.toString());Files.move(root.resolve("rope-state.json.tmp"),path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);if(finished || ticks%20==0 || report.has("nativeServerStopping"))Files.writeString(root.resolve("rope-server-trace.json"),new GsonBuilder().setPrettyPrinting().create().toJson(report));}catch(Exception e){throw new IllegalStateException(e);}}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}
