/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.WingsuitState;
import com.diggydwarff.parachutist.ParachuteState;
import com.diggydwarff.parachutist.WingsuitRig;
import design.inherent.skyweavecompat.parachutist.CanopySources;
import design.inherent.skyweavecompat.parachutist.RopeFlight;
import design.inherent.skyweavecompat.parachutist.CanopyModule;
import com.tiviacz.travelersbackpack.inventory.BackpackWrapper;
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
    private final String landing, canopy;
    private CanopySources.Binding canopyBinding;
    private int ownedRideTicks, openRideTicks;
    private boolean reopened;
    private final boolean safeLanding;
    private final boolean zipline;
    private RopePlungerSetup plungers;
    private ServerPlayer player;
    private MinecraftServer server;
    private ServerRopeStrand strand;
    private ItemStack suit, back, armor;
    private String phase = "await-join";
    private boolean finished, sawFlight, sawRide, stopped, rearmed;
    private int ticks, sequence, rideTicks, wingRideTicks, packetStarts, packetStops, startCommands, detachedTicks, detachedFlightTicks;
    private int fallEvents,fallResults,cancelledFalls,fallDamageEvents;
    private boolean landed;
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
            landing = marker.has("ropeLanding") ? marker.get("ropeLanding").getAsString() : "";
            canopy=marker.has("ropeCanopy")?marker.get("ropeCanopy").getAsString():"";
            check(canopy.isEmpty() || java.util.Set.of("rig","backpack").contains(canopy) && !restart && !lifecycle && !transfer && landing.isEmpty(),"Canopy rope profile overlaps wing control");
            if(!canopy.isEmpty())check(design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.PARACHUTIST_EQUIPMENT),"Canopy equipment adapter not admitted");
            if(canopy.equals("backpack"))check(design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.PARACHUTIST_BACKPACK),"Backpack canopy adapter not admitted");
            safeLanding=marker.get("safeLanding").getAsBoolean();
            zipline=marker.has("ropeZipline") && marker.get("ropeZipline").getAsBoolean();
            check(!zipline || plunger && !lifecycle && !rearm && !plungerLifecycle && !restart,"Zipline requires its separate plunger profile");
            check(landing.isEmpty() || java.util.Set.of("resumed","stowed").contains(landing),"Unknown rope landing mode");
            check(!restart || (transfer || !landing.isEmpty()) && !rearm && !plungerLifecycle,"Restart requires its separate transfer/landing profile");
            check(!plungerLifecycle || plunger && transfer && !rearm,"Plunger lifecycle requires its separate transfer profile");
            check(!rearm || transfer,"Controlled re-arm requires the transfer profile");
            check(!plunger || !lifecycle,"Plunger baseline cannot claim the strand lifecycle kernel");
            check(!transfer || !lifecycle,"Transfer observation and strand kernel are separate profiles");
            check(!safeLanding,"Custom safe landing is retired from the current candidate");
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
            if(!landing.isEmpty())report.addProperty("scope","Original pre-tick keyboard wing/rope/Jump journey through a real supported landing. Optional explicit restart and one original client turn for dive; native final fall dispatcher/damage/replicated health. Owned platform/health fixture only; no server flight, damage, teleport-after-detach or episode writes.");
            if(zipline)report.addProperty("scope","Original horizontal plunger launcher pair, native tagged wrench hover/Use zipline and Shift release. Actual PlungerZiplineController/source identity, flight and wear; no private flight/controller writes, moving-host or tracked rendering claim.");
            if(!canopy.isEmpty())report.addProperty("scope","Original H deployment, native hover/Use custom rope ride and Shift detach, actual server rope authority/stow, no automatic restart and fresh-H same-source reentry. Fixture equipment/source creation only; no private controller/flight writes, hardware or full E0 claim.");
            active = this;
        } catch (Exception e) { throw new IllegalStateException("Rope fixture admission failed",e); }
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            check(player == null && e.getEntity() instanceof ServerPlayer, "Unexpected rope actor");
            player = (ServerPlayer)e.getEntity(); server = player.server;
            check(player.getGameProfile().getName().equals("E0WingProbe") && server.getPlayerCount()==1, "Wrong rope actor");
            report.addProperty("uuid",player.getUUID().toString()); report.addProperty("memoryConnection",player.connection.getConnection().isMemoryConnection());
            player.setGameMode(GameType.CREATIVE); player.setNoGravity(true);
            if(!landing.isEmpty()){player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);player.setHealth(100);}
            var inventory = CuriosApi.getCuriosInventory(player).orElseThrow();
            var body = inventory.getStacksHandler("body").orElseThrow().getStacks();
            var backSlots = inventory.getStacksHandler("back").orElseThrow().getStacks();
            check(body.getSlots()==1 && backSlots.getSlots()==1,"Actual native equipment capacities differ");
            check(body.insertItem(0,BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:wingsuit")).getDefaultInstance(),false).isEmpty(),"Body suit refused");
            check(backSlots.insertItem(0,BuiltInRegistries.ITEM.get(ResourceLocation.parse("travelersbackpack:standard")).getDefaultInstance(),false).isEmpty(),"Back backpack refused");
            suit=body.getStackInSlot(0);
            if(!canopy.isEmpty()) {
                var payload=BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:blue_parachute")).getDefaultInstance();
                if(canopy.equals("rig"))check(WingsuitRig.attach(suit,payload),"Native rope rig setup refused");
                else BackpackWrapper.fromStack(backSlots.getStackInSlot(0)).getUpgrades().setStackInSlot(0,
                    CanopyModule.create(payload,BuiltInRegistries.ITEM.get(ResourceLocation.parse("travelersbackpack:blank_upgrade")).getDefaultInstance()));
            }
            back=backSlots.getStackInSlot(0).copy();
            armor=new ItemStack(Items.IRON_CHESTPLATE);armor.setDamageValue(17);player.setItemSlot(EquipmentSlot.CHEST,armor.copy());
            player.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
            if(plunger)plungers=new RopePlungerSetup(player,zipline);
            else {
                var connector=BuiltInRegistries.BLOCK.get(ResourceLocation.parse("simulated:rope_connector"));
                check(connector!=Blocks.AIR,"Native rope connector missing");
                var state=connector.defaultBlockState().setValue(BlockStateProperties.FACING,Direction.NORTH);
                player.serverLevel().setBlock(first,state,3);player.serverLevel().setBlock(last,state,3);
            }
            for(int x=-4;x<=4;x++)for(int z=-4;z<=(landing.isEmpty()?9:32);z++)player.serverLevel().setBlock(new BlockPos(x,100,z),Blocks.STONE.defaultBlockState(),3);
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
                            var held=zipline?BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:wrench")).getDefaultInstance():ItemStack.EMPTY;
                            check(!zipline || com.simibubi.create.AllTags.AllItemTags.CHAIN_RIDEABLE.matches(held),"Native zipline item tag differs");
                            player.setItemSlot(EquipmentSlot.MAINHAND,held);
                            report.addProperty("nativeZiplineItem",zipline);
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
                        if(op.equals("start")){check(phase.equals("ready"),"Rope start outside ready");player.setGameMode(GameType.SURVIVAL);player.setNoGravity(false);player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);var entry=plunger?plungers.entry(!canopy.isEmpty() && zipline?1.5:3):new net.minecraft.world.phys.Vec3(.5,160,2.5);player.connection.teleport(entry.x,entry.y,entry.z,0,0);phase="flight";record("native-flight-input-ready");}
                        else {check(op.equals("finish") && (canopy.isEmpty()?sawFlight:reopened && !ParachuteState.deployed(player) && canopyBinding!=null && ownedRideTicks>=60 && openRideTicks==0) && sawRide && stopped && rideTicks>=60 && packetStarts>0 && packetStops==1 && (!rearm || rearmed),"Incomplete native rope journey");if(restart && !landing.equals("stowed"))check(detachedFlightTicks>=12 && startCommands>=2,"Native post-detach wing restart incomplete");if(!landing.isEmpty())check(landed && fallEvents==1 && fallResults==1,"Native landing dispatch incomplete/duplicated");if(lifecycle)report.add("lifecycleKernel",RopeLifecycleProbe.run(player,strand));if(plungerLifecycle)report.add("plungerLifecycleKernel",PlungerLifecycleProbe.run(player,plungers.first(),plungers.second()));finished=true;phase="complete";report.addProperty("passed",true);}
                    }
                }
                if(phase.equals("flight") || phase.equals("ride") || phase.equals("detached")) {
                    boolean flying=WingsuitState.flying(player);sawFlight|=flying;
                    if(!canopy.isEmpty()) {
                        boolean open=ParachuteState.deployed(player);
                        var binding=((CanopySources.Owner)player).skyweave$canopyBinding();
                        if(!sawRide && open && canopyBinding==null) {
                            canopyBinding=binding;check(binding!=null && binding.backpack()==canopy.equals("backpack"),"Wrong rope canopy source");
                        }
                        if(!stopped && RopeFlight.blocked(player)) {
                            ownedRideTicks++;if(open && ownedRideTicks>=3)openRideTicks++;
                            if(ownedRideTicks>=3)check(!open && binding==null,"Canopy remained deployed on authoritative custom rope");
                        }
                        if(stopped && !reopened && open) {
                            check(detachedTicks>=20 && !RopeFlight.blocked(player) && binding!=null && canopyBinding!=null
                                && binding.backpack()==canopyBinding.backpack() && ItemStack.matches(binding.canopy(),canopyBinding.canopy()),"Early/changed rope canopy reentry");
                            reopened=true;
                        }
                        check(suit.getDamageValue()==0,"Canopy rope journey damaged wing");
                    }
                    if(stopped){detachedTicks++;if(flying)detachedFlightTicks++;}
                    if(sawRide && !stopped){rideTicks++;if(flying)wingRideTicks++;}
                    if(rearm && !rearmed && sawRide && !stopped && rideTicks==20) {
                        check(!plunger || plungers.valid(plungers.first().getUUID()),"Re-arm native pair expired");
                        record("controlled-rearm-before");
                        player.stopFallFlying();
                        record("controlled-rearm-original-stop-return");
                        boolean accepted=player.tryToStartFallFlying();
                        var row=record("controlled-rearm-original-start-return");
                        row.addProperty("accepted",accepted);
                        row.addProperty("newEpisode",false);
                        row.addProperty("privateEpisodeWrites",false);
                        rearmed=true;
                    }
                    record("native-server-sample");
                    if(!landing.isEmpty() && stopped && player.onGround() && player.mainSupportingBlockPos.isPresent() && fallResults==0)
                        record("unconfirmed-ground-before-fall-dispatch");
                    if(!landing.isEmpty() && stopped && player.onGround() && player.mainSupportingBlockPos.isPresent() && fallResults>0) {
                        boolean protectedLanding=safeLanding && landing.equals("resumed");
                        check(fallEvents==1 && fallResults==1 && cancelledFalls==(protectedLanding?1:0),"Native fall result differs/missing");
                        check(protectedLanding ? player.getHealth()==100 && fallDamageEvents==0 : player.getHealth()>0 && player.getHealth()<100 && fallDamageEvents==1,"Native landing health/damage differs");
                        if(landing.equals("stowed"))check(detachedFlightTicks==0,"Stowed control entered flight after detach");
                        landed=true;phase="landed";record("native-supported-landing");
                    }
                }
                write();
            }catch(Throwable t){t.printStackTrace();finished=true;phase="failed";report.addProperty("passed",false);report.addProperty("error",t.toString());write();}
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,true,(net.neoforged.neoforge.event.entity.living.LivingFallEvent e)->{
            if(landing.isEmpty() || e.getEntity()!=player || !stopped || finished)return;
            check(player.server.isSameThread(),"Fall event left server owner thread");fallEvents++;
            var row=record("native-fall-event");row.addProperty("distance",e.getDistance());row.addProperty("multiplier",e.getDamageMultiplier());row.addProperty("cancelledAtLowest",e.isCanceled());
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post e)->{
            if(landing.isEmpty() || e.getEntity()!=player || !stopped || finished || !e.getSource().is(net.minecraft.world.damagesource.DamageTypes.FALL))return;
            check(player.server.isSameThread(),"Damage event left server owner thread");fallDamageEvents++;
            var row=record("native-fall-damage-post");row.addProperty("originalDamage",e.getOriginalDamage());row.addProperty("healthDamage",e.getNewDamage());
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
    public static void fallResult(net.minecraft.world.entity.LivingEntity actor,float distance,float multiplier,float[] result) {
        var self=active;if(self==null || self.landing.isEmpty() || actor!=self.player || self.finished || !self.stopped || !self.player.server.isSameThread())return;
        self.fallResults++;if(result==null)self.cancelledFalls++;
        var row=self.record("native-final-fall-result");row.addProperty("distance",distance);row.addProperty("multiplier",multiplier);row.addProperty("finalCancelled",result==null);
        if(result!=null){row.addProperty("returnedDistance",result[0]);row.addProperty("returnedMultiplier",result[1]);}
    }
    private JsonObject record(String operation){
        check(events.size()<4000,"Rope journal bound exceeded");var row=new JsonObject();row.addProperty("operation",operation);row.addProperty("serverTick",server.getTickCount());row.addProperty("phase",phase);row.addProperty("actorTick",player.tickCount);row.addProperty("wingFlying",WingsuitState.flying(player));row.addProperty("canopyOpen",ParachuteState.deployed(player));row.addProperty("ropeBlocked",!canopy.isEmpty() && RopeFlight.blocked(player));row.addProperty("ownedRideTicks",ownedRideTicks);row.addProperty("openRideTicks",openRideTicks);row.addProperty("fallFlying",player.isFallFlying());row.addProperty("onClimbable",player.onClimbable());row.addProperty("onGround",player.onGround());row.addProperty("passenger",player.isPassenger());row.addProperty("suitDamage",suit.getDamageValue());row.addProperty("sourceMatches",WingsuitState.equipped(player)==suit);row.addProperty("x",player.getX());row.addProperty("y",player.getY());row.addProperty("z",player.getZ());row.addProperty("fallDistance",player.fallDistance);row.addProperty("rideTicks",rideTicks);row.addProperty("wingRideTicks",wingRideTicks);row.addProperty("ropeOwnerLoaded",strand!=null && strand.isOwnerLoaded(player.serverLevel()));
        if(lifecycle || transfer || !landing.isEmpty()){
            row.addProperty("episodeTrackingAvailable",false);
            row.addProperty("episodePresent",false);
        }
        if(!landing.isEmpty()){
            row.addProperty("health",player.getHealth());row.addProperty("onGround",player.onGround());row.addProperty("supportPresent",player.mainSupportingBlockPos.isPresent());row.addProperty("pitch",player.getXRot());row.addProperty("fallEvents",fallEvents);row.addProperty("fallResults",fallResults);row.addProperty("fallDamageEvents",fallDamageEvents);
            player.mainSupportingBlockPos.ifPresent(pos->{row.addProperty("supportX",pos.getX());row.addProperty("supportY",pos.getY());row.addProperty("supportZ",pos.getZ());row.addProperty("supportBlock",BuiltInRegistries.BLOCK.getKey(player.serverLevel().getBlockState(pos).getBlock()).toString());});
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
    private void write(){try{var state=new JsonObject();state.addProperty("phase",phase);state.addProperty("sequence",sequence);state.addProperty("nativeStartReady",player!=null && startReady());state.addProperty("rideTicks",rideTicks);state.addProperty("canopyOpen",player!=null && ParachuteState.deployed(player));state.addProperty("airborneFalling",player!=null && !player.onGround() && player.fallDistance>.05f);state.addProperty("ownedRideTicks",ownedRideTicks);state.addProperty("detachedTicks",detachedTicks);state.addProperty("reopened",reopened);state.addProperty("packetStarts",packetStarts);state.addProperty("packetStops",packetStops);if(!landing.isEmpty()){state.addProperty("serverHealth",player.getHealth());state.addProperty("landed",landed);}if(restart){state.addProperty("serverWingFlying",WingsuitState.flying(player));state.addProperty("serverFallFlying",player.isFallFlying());state.addProperty("detachedTicks",detachedTicks);state.addProperty("detachedFlightTicks",detachedFlightTicks);state.addProperty("startCommands",startCommands);}if(strand!=null)state.addProperty("ropeUuid",strand.getUUID().toString());else if(plunger && plungers.first()!=null && plungers.second()!=null){state.addProperty("ropeUuid",plungers.first().getUUID().toString());state.addProperty("otherPlungerUuid",plungers.second().getUUID().toString());}if(report.has("error"))state.add("error",report.get("error"));var path=root.resolve("rope-state.json");Files.writeString(root.resolve("rope-state.json.tmp"),state.toString());Files.move(root.resolve("rope-state.json.tmp"),path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);if(finished || ticks%20==0 || report.has("nativeServerStopping"))Files.writeString(root.resolve("rope-server-trace.json"),new GsonBuilder().setPrettyPrinting().create().toJson(report));}catch(Exception e){throw new IllegalStateException(e);}}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}
