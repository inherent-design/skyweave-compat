/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.*;
import com.google.gson.*;
import com.tiviacz.travelersbackpack.capability.AttachmentUtils;
import com.tiviacz.travelersbackpack.inventory.BackpackWrapper;
import design.inherent.skyweavecompat.parachutist.CanopyModule;
import design.inherent.skyweavecompat.parachutist.CanopySources;
import java.nio.file.*;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import top.theillusivec4.curios.api.CuriosApi;

/** Files arrange an owned fixture; deployment itself must arrive through the original TCP input path. */
public final class CanopySessionProbe {
    private static CanopySessionProbe active;
    private static final List<String> CASES = List.of("rig", "backpack", "both", "backpack-bound");
    private static final List<String> ACTION_CASES = List.of("rig-use", "backpack-use", "rig-sneak-use", "closed-rig-sneak-use", "wing-use");
    private static final List<String> USE_CASES = List.of("wing-bow", "rig-apple", "backpack-apple", "rig-bow", "backpack-bow");
    private static final List<String> CLIMB_CASES = List.of("rig-ladder", "backpack-ladder", "exhausted-rig-ladder");
    private static final List<String> LIFECYCLE_CASES = List.of("rig-dimension", "backpack-dimension", "rig-death", "backpack-death");
    private static final List<String> RECONNECT_CASES = List.of("rig-reconnect", "backpack-reconnect");
    private static final List<String> MENU_CASES=List.of("backpack-menu");
    private boolean upgradeMenu,presentation,nativePouchControl,tracking,instruments;
    private ServerPlayer trackingViewer;
    private boolean trackingTransitions,viewerAway;
    private int nativeTrackingStarts,nativeTrackingStops,trackingStartsAt,trackingStopsAt;
    private ItemStack withdrawnSource=ItemStack.EMPTY;
    private final java.util.Map<Integer,ItemStack> trackingRecovered=new java.util.LinkedHashMap<>();
    private int trackingActiveTicks;
    private net.minecraft.nbt.CompoundTag presentationGear;
    private ItemStack menuOriginal=ItemStack.EMPTY,menuSpare=ItemStack.EMPTY,menuBody=ItemStack.EMPTY,menuArmor=ItemStack.EMPTY;
    private boolean menuAdmissionChecked,menuRefusalInspected;
    private boolean lifecycle,reconnect;
    private ServerPlayer lifecycleOld;
    private net.minecraft.server.level.ServerLevel lifecycleLevel;
    private net.minecraft.nbt.CompoundTag lifecycleGear;
    private int dimensionEvents,deathEvents,respawnEvents,logoutEvents,loginEvents;
    private final Path root;
    private final JsonObject marker, report = new JsonObject();
    private final JsonArray frames = new JsonArray(), cases = new JsonArray(), toggles = new JsonArray();
    private MinecraftServer server;
    private ServerPlayer player;
    private String mode = "none", phase = "await-join", setupName = "";
    private int sequence, ticks, phaseAt, togglesAt;
    private boolean finished;
    private boolean actions;
    private CanopyEntityUseFixture entityUse;
    private GrappleWingFixture grappleCanopy;
    private String grappleProfile;
    private CanopyLandingFixture grappleLanding;
    private int canopyJointTicks;
    private boolean ongoing, sawUseStart;
    private boolean transitionUse;
    private boolean climbing;
    private int climbTicks, initialSuitDamage;
    private double climbMoveY;
    private int useStartedAt = -1, arrows;
    private final JsonArray useEvents = new JsonArray();
    private int itemFinishes;
    private int placements, placementsAt;
    private ItemStack rig = ItemStack.EMPTY, rigCanopy = ItemStack.EMPTY, packCanopy = ItemStack.EMPTY;
    private CanopySources.Binding first;

    CanopySessionProbe() {
        try {
            root = Path.of(System.getProperty("neighbors.probe.wingsuitRoot")).toRealPath();
            marker = JsonParser.parseString(Files.readString(root.resolve("wingsuit-client-fixture.json"))).getAsJsonObject();
            check(marker.get("owner").getAsString().equals("skyweave-canopy-session") && marker.get("canopySession").getAsBoolean(), "Wrong canopy fixture owner");
            if(marker.has("canopyEntityUse") && marker.get("canopyEntityUse").getAsBoolean())entityUse=new CanopyEntityUseFixture(report);
            if(marker.has("canopyGrapple") && !marker.get("canopyGrapple").isJsonNull()){
                grappleProfile=marker.get("canopyGrapple").getAsString();check(java.util.Set.of("rig-first","backpack-wing-first","backpack-first").contains(grappleProfile),"Unknown canopy hook profile");grappleCanopy=new GrappleWingFixture("single","none",!marker.get("nativeSharedUse").getAsBoolean());
                if(marker.has("canopyLanding") && !marker.get("canopyLanding").isJsonNull())grappleLanding=new CanopyLandingFixture(marker.get("canopyLanding").getAsString(),report);
                for(var id:List.of("grapplemod","yet_another_config_lib_v3"))check(hash(net.neoforged.fml.ModList.get().getModFileById(id).getFile().getFilePath()).equals(marker.getAsJsonObject("inputs").getAsJsonObject(id).get("sha256").getAsString()),"Actual native hook archive differs");
            }
            instruments=marker.has("canopyInstruments") && marker.get("canopyInstruments").getAsBoolean();
            actions = marker.has("canopyActions") && marker.get("canopyActions").getAsBoolean();
            ongoing = marker.has("canopyOngoingUse") && marker.get("canopyOngoingUse").getAsBoolean();
            transitionUse = marker.has("canopyUseTransitions") && marker.get("canopyUseTransitions").getAsBoolean();
            presentation=marker.has("canopyPresentation") && marker.get("canopyPresentation").getAsBoolean();
            tracking=marker.has("canopyTrackingRole") && marker.get("canopyTrackingRole").getAsString().equals("primary");
            trackingTransitions=marker.has("canopyTrackingTransitions") && marker.get("canopyTrackingTransitions").getAsBoolean();
            check(!trackingTransitions || tracking,"Transitions require paired primary");
            if(tracking) {
                check(presentation,"Tracking requires presentation");
                var other=Path.of(marker.get("trackingPeerRoot").getAsString()).toRealPath();
                var peer=JsonParser.parseString(Files.readString(other.resolve("wingsuit-client-fixture.json"))).getAsJsonObject();
                check(!other.equals(root) && peer.get("canopyTrackingRole").getAsString().equals("viewer") && peer.get("subjectName").getAsString().equals("E0CanopyViewer")
                        && Path.of(peer.get("trackingPeerRoot").getAsString()).toRealPath().equals(root) && peer.get("inputs").equals(marker.get("inputs")) && peer.get("trackingNonce").equals(marker.get("trackingNonce")) && peer.get("tcpPort").equals(marker.get("tcpPort")),"Unmatched native server tracking pair");
            }
            nativePouchControl=marker.has("nativePouchControl") && marker.get("nativePouchControl").getAsBoolean();
            upgradeMenu=marker.has("canopyUpgradeMenu") && marker.get("canopyUpgradeMenu").getAsBoolean();
            reconnect=marker.has("canopyReconnect") && marker.get("canopyReconnect").getAsBoolean();
            lifecycle = marker.has("canopyLifecycle") && marker.get("canopyLifecycle").getAsBoolean();
            climbing = marker.has("canopyClimbing") && marker.get("canopyClimbing").getAsBoolean();
            for (var id : List.of("skyweave_compat", "parachutist", "travelersbackpack")) {
                var path = net.neoforged.fml.ModList.get().getModFileById(id).getFile().getFilePath();
                check(hash(path).equals(marker.getAsJsonObject("inputs").getAsJsonObject(id).get("sha256").getAsString()), "Actual server archive differs: " + id);
            }
            report.addProperty("scope", "Real TCP client and original H/toggle with native source/retirement; explicit fixture equipment/teleport/source-withdrawal setup, not actual menu, physical hardware, saved migration, or full E0 acceptance");
            if (actions) report.addProperty("scope", "Actual native keyboard rebind/H rejection and MouseHandler Use over TCP; original block placement/debit and SneakUse/wing-mode policy. Fixture equipment, wall, teleport and source reset; no hardware, menu, grapple, remote viewer or whole-cohort claim");
            if (ongoing) report.addProperty("scope", "Native mouse starts apple Use before flight; native Jump enters wing flight while Use stays held. Observe actual start/finish, inventory and hunger across36native ticks. Fixture equipment/teleport/hunger only; no hardware, landing, hook, menu or whole-cohort claim");
            if (transitionUse) report.addProperty("scope", "Original mouse charges bow before native wing entry; no release projectile/debit allowed. Separate H-deployed rig/backpack apple and charged-bow Use must retain native finish/release/projectile/debit. Actual TCP; fixture equipment, ammo, hunger and teleport only, no hit/damage, physical hardware, within-tick boundary or whole-cohort claim");
            if (climbing) report.addProperty("scope", "Actual TCP native H deployment, descent into an actual ladder, original forward climb/strafe exit and fresh-H reentry. Rig/backpack/exhausted-rig sources; fixture equipment, ladder and teleport setup. No hardware, custom rope, remote actor, shader or whole-cohort claim");
            if(lifecycle)report.addProperty("scope","Actual TCP H-deployed rig/backpack, original cross-dimension teleport and native death/automatic respawn with keepInventory. Native event resets must retire binding, source gear must survive unchanged, closed observation and fresh-H same-payload reentry. Fixture equipment/game rules/transition only; no portal-block, default death-drop, reconnect, fresh-JVM or whole-E0 claim.");
            if(reconnect)report.addProperty("scope","Actual TCP native logout/login on the same server/client JVMs, original PlayerList save/load into a new ServerPlayer/connection. Bound rig/backpack retirement, exact saved gear, twenty closed ticks and original H same-payload reentry. Fixture equipment/connection-close initiation only; no fresh-JVM, default death-drop, remote rendering or whole-E0 claim.");
            if(upgradeMenu)report.addProperty("scope","Actual TCP native H and worn backpack menu opening, native widget removal/slot reinsertion, source retirement/reentry, and native inventory crafting recovery. Fixture equipment/module/cargo and read-only final inspection only, no post-setup upgrade-manager writes. Native GUI callbacks, not hardware, hostile packet controls, fresh-JVM or whole E0 acceptance.");
        } catch (Exception e) { throw new IllegalStateException("Refusing unmarked canopy fixture", e); }
        active = this;
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            server = event.getServer();
            check(server.isDedicatedServer() && server.getPort() == marker.get("tcpPort").getAsInt(), "Wrong canopy server transport");
            try {
                var process = JsonParser.parseString(Files.readString(net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve("owned-startup-fixture.json"))).getAsJsonObject();
                check(process.get("owner").getAsString().equals("startup_probe.py") && process.get("artifactSha256").equals(marker.get("productSha256")), "Wrong native server root");
            } catch (Exception failure) { throw new IllegalStateException(failure); }
            check(ParachuteConfig.DEPLOYMENT_TICKS.get() == 0, "Native instant deployment setting absent");
            if (ongoing || transitionUse) {
                // Peaceful independently replenishes hunger every ten player ticks.
                // Keep the no-food-effects assertion meaningful without rewriting hunger during observation.
                server.setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
                check(server.overworld().getDifficulty() == net.minecraft.world.Difficulty.NORMAL, "Ongoing Use requires native Normal difficulty");
                report.addProperty("nativeDifficulty", server.overworld().getDifficulty().getKey());
            }
            if(lifecycle) {
                server.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY).set(true,server);
                server.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DO_IMMEDIATE_RESPAWN).set(true,server);
            }
            write();
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,(PlayerEvent.PlayerChangedDimensionEvent event)->{
            if(!lifecycle || event.getEntity()!=player || !phase.equals("transitioning"))return;
            check(mode.endsWith("dimension") && player==lifecycleOld && player.serverLevel()!=lifecycleLevel,"Unexpected native dimension replacement");
            dimensionEvents++;checkClosedLifecycle();phase="lifecycle-settling";phaseAt=ticks;
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event)->{
            if(!lifecycle || event.getEntity()!=player || !phase.equals("transitioning"))return;
            check(mode.endsWith("death"),"Unexpected native death");deathEvents++;checkClosedLifecycle();
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent event)->{
            if(!lifecycle || !(event.getEntity() instanceof ServerPlayer next) || !next.getUUID().equals(lifecycleOld==null?null:lifecycleOld.getUUID()))return;
            check(phase.equals("transitioning") && mode.endsWith("death") && next!=lifecycleOld && next.connection==lifecycleOld.connection,"Unexpected native respawn owner");
            player=next;respawnEvents++;checkClosedLifecycle();phase="lifecycle-settling";phaseAt=ticks;
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if(tracking && event.getEntity() instanceof ServerPlayer joined && joined.getGameProfile().getName().equals("E0CanopyViewer")) {
                check(trackingViewer==null && !joined.connection.getConnection().isMemoryConnection(),"Unexpected native canopy viewer");
                trackingViewer=joined;joined.setGameMode(GameType.SPECTATOR);joined.connection.teleport(.5,403,-9.5,0,0);
                report.addProperty("viewerUuid",joined.getUUID().toString());write();return;
            }
            check(event.getEntity() instanceof ServerPlayer && event.getEntity().getGameProfile().getName().equals(marker.has("subjectName")?marker.get("subjectName").getAsString():"E0CanopyProbe") && player == null, "Unexpected canopy actor");
            player = (ServerPlayer)event.getEntity();
            report.addProperty("uuid", player.getUUID().toString());
            check(!player.connection.getConnection().isMemoryConnection(), "Canopy actor is not actual TCP");
            check(player.connection.hasChannel(design.inherent.skyweavecompat.parachutist.CanopySourcePacket.TYPE)!=nativePouchControl, "Canopy source channel differs from active/native control");
            if(reconnect && phase.equals("await-reconnect")) {
                check(player!=lifecycleOld && player.connection!=lifecycleOld.connection && player.getUUID().equals(lifecycleOld.getUUID()),"Reconnect retained old actor/connection or changed identity");
                check(!ParachuteState.deployed(lifecycleOld) && ((CanopySources.Owner)lifecycleOld).skyweave$canopyBinding()==null,"Native logout retained old source");
                loginEvents++;phase="lifecycle-settling";phaseAt=ticks;
            } else phase = "joined";
            write();
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.StartTracking event)->{if(tracking && event.getEntity()==trackingViewer && event.getTarget()==player)nativeTrackingStarts++;});
        NeoForge.EVENT_BUS.addListener((PlayerEvent.StopTracking event)->{if(tracking && event.getEntity()==trackingViewer && event.getTarget()==player)nativeTrackingStops++;});
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if(event.getEntity()==player && reconnect && phase.equals("disconnecting-ready") && !finished) {
                logoutEvents++;player=null;phase="await-reconnect";phaseAt=ticks;write();return;
            }
            if (event.getEntity() == player && !finished) {
                finished = true; report.addProperty("error", "Owned actor disconnected before canopy completion"); write(); server.halt(false);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> { if (event.getServer() == server && !finished) tick(); });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> { if (event.getServer() == server) write(); });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent event) -> {
            if (actions && event.getEntity() == player) {
                check(event.getPlacedBlock().is(net.minecraft.world.level.block.Blocks.WALL_TORCH), "Unexpected native placed block");
                placements++;
            }
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, true,
                (net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Start event) -> {
                    if (ongoing && event.getEntity() == player && event.getItem().is(Items.APPLE) && !event.isCanceled() && !WingsuitState.flying(player)) {
                        check(event.getDuration() == 32, "Pinned native apple duration differs"); sawUseStart = true; report.addProperty("nativeUseStartTick", ticks);
                    }
                    if (transitionUse && event.getEntity() == player && event.getItem().is(useItem()) && !event.isCanceled()) {
                        check(event.getDuration() == (mode.endsWith("bow") ? 72000 : 32), "Native transition Use duration differs");
                        if (useStartedAt < 0) useStartedAt = ticks;
                        useEvent("start", event.getDuration(), false);
                    }
                });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Finish event) -> {
            if ((ongoing || transitionUse) && event.getEntity() == player && event.getItem().is(Items.APPLE)) { itemFinishes++; report.addProperty("finishedDuringWingFlight", WingsuitState.flying(player)); }
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, true,
                (net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Stop event) -> {
                    if (transitionUse && event.getEntity() == player) useEvent("stop", event.getDuration(), event.isCanceled());
                });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) -> {
            if (transitionUse && player != null && event.getEntity() instanceof net.minecraft.world.entity.projectile.AbstractArrow arrow && arrow.getOwner() == player) {
                arrows++; useEvent("arrow", 0, false);
            }
        });
    }
    public static void grappleKey(ServerPlayer player,ItemStack source,String key,boolean down,boolean after){var a=active;if(a==null || a.player!=player || a.grappleCanopy==null)return;check(player.server.isSameThread(),"Hook callback has foreign thread");var calls=a.report.has("nativeCanopyHookKeys")?a.report.getAsJsonArray("nativeCanopyHookKeys"):new JsonArray();check(calls.size()<16,"Hook callback bound exceeded");var row=new JsonObject();row.addProperty("key",key);row.addProperty("down",down);row.addProperty("after",after);row.addProperty("heldReference",source==player.getMainHandItem());row.addProperty("heldValue",ItemStack.matches(source,player.getMainHandItem()));row.addProperty("tick",a.ticks);calls.add(row);a.report.add("nativeCanopyHookKeys",calls);a.grappleCanopy.key(key,down,after);}
    public static void grappleMovement(ServerPlayer player, com.yyon.grapplinghook.network.serverbound.PlayerMovementC2SPayload payload, boolean after) {
        var a=active;if(a!=null && a.player==player && a.grappleLanding!=null)a.grappleLanding.movement(payload,after);
    }
    public static void canopySet(ServerPlayer player, boolean value) {
        var a=active;if(a!=null && a.player==player && a.grappleLanding!=null)a.grappleLanding.set(value);
    }
    public static void toggle(ServerPlayer player) {
        if (active != null && active.player == player) {
            var row = new JsonObject(); row.addProperty("case", active.mode); row.addProperty("tick", active.ticks);
            row.addProperty("nativeOpenBefore", ParachuteState.deployed(player));
            row.addProperty("caller", StackWalker.getInstance().walk(s -> s.skip(2).limit(8).map(f -> f.getClassName() + "." + f.getMethodName()).toList()).toString());
            active.toggles.add(row);
        }
    }
    private void tick() {
        try {
            check(++ticks < (tracking?7200:4000), "Canopy fixture exceeded bounded server lifetime");
            if(tracking && player!=null && !mode.equals("none")) {
                check(++trackingActiveTicks<4000,"Active tracking exceeded original journey bound");
                check(trackingViewer!=null && trackingViewer.isSpectator() && (!trackingViewer.hasDisconnected() || Files.isRegularFile(root.resolve("canopy-viewer-done.json"))),"Canopy tracking viewer lost its server owner");
                if(ticks%5==0 && !trackingViewer.hasDisconnected())trackingViewer.connection.teleport(player.getX()+(viewerAway?512:0),player.getY()+3,player.getZ()-10,0,0);
            }
            var command = root.resolve("canopy-command.json");
            if (Files.isRegularFile(command)) {
                check(Files.size(command) < 4096, "Canopy command bound exceeded");
                var value = JsonParser.parseString(Files.readString(command)).getAsJsonObject(); int next = value.get("sequence").getAsInt();
                if (next > sequence) {
                    check(next == sequence + 1 && value.get("nonce").equals(marker.get("nonce")), "Wrong canopy request ordering/owner");
                    sequence = next; String operation = value.get("operation").getAsString();
                    if (operation.equals("begin")) begin(value.get("case").getAsString());
                    else if(operation.equals("arrange-entity")) {
                        check(entityUse!=null && (mode.startsWith("wing")?phase.equals("ready") && WingsuitState.flying(player):phase.equals("opened")),"Target request outside native flight");entityUse.spawn();phase="entity-ready";phaseAt=ticks;
                    } else if(operation.equals("inspect-entity")) {
                        check(entityUse!=null && phase.equals("entity-ready") && ticks-phaseAt>=8,"Early entity effect inspection");entityUse.inspect();phase="used";phaseAt=ticks;
                    } else if(operation.equals("complete-entity")) {
                        check(entityUse!=null && phase.equals("used") && !ParachuteState.deployed(player) && toggles.size()-togglesAt==(mode.startsWith("wing")?0:2),"Entity finish/toggle count differs");var done=entityUse.result();done.addProperty("nativeToggles",toggles.size()-togglesAt);cases.add(done);phase="case-complete";phaseAt=ticks;
                    } else if(operation.equals("tracking-depart") || operation.equals("tracking-return")) {
                        check(trackingTransitions && ParachuteState.deployed(player) && first==((CanopySources.Owner)player).skyweave$canopyBinding(),"Tracking transition lost its original deployed source");
                        boolean leaving=operation.equals("tracking-depart");check(phase.equals(leaving?"opened":"tracking-away"),"Unexpected tracking phase");
                        viewerAway=leaving;phase=leaving?"tracking-away":"tracking-returning";phaseAt=ticks;
                    } else if(operation.equals("tracking-withdraw")) {
                        check(trackingTransitions && phase.equals("tracking-returning") && !viewerAway && nativeTrackingStarts-trackingStartsAt>=1 && nativeTrackingStops-trackingStopsAt>=1,"Source withdrawal before native tracking reentry");
                        check(ParachuteState.deployed(player) && first==((CanopySources.Owner)player).skyweave$canopyBinding() && player.getInventory().getItem(mode.equals("rig")?9:10).isEmpty(),"Source withdrawal lost original binding or inventory destination");
                        if(mode.equals("rig")){withdrawnSource=body().getStackInSlot(0);body().setStackInSlot(0,ItemStack.EMPTY);}
                        else {check(mode.equals("backpack"),"Unexpected tracking source");withdrawnSource=AttachmentUtils.getBackpackWrapper(player,AttachmentUtils.UPGRADES_ONLY.get()).getUpgrades().extractItem(0,1,false);}
                        check(!withdrawnSource.isEmpty(),"No native source was withdrawn");player.getInventory().setItem(mode.equals("rig")?9:10,withdrawnSource);trackingRecovered.put(mode.equals("rig")?9:10,withdrawnSource.copy());presentationGear=presentationSnapshot();phase="tracking-withdrawing";phaseAt=ticks;
                    } else if(operation.equals("tracking-complete")) {
                        check(trackingTransitions && phase.equals("tracking-retired") && ticks-phaseAt>=20 && !ParachuteState.deployed(player) && ((CanopySources.Owner)player).skyweave$canopyBinding()==null && trackingRecovered.entrySet().stream().allMatch(e->ItemStack.matches(player.getInventory().getItem(e.getKey()),e.getValue())) && toggles.size()-togglesAt==1,"Tracked source retirement/custody/no-failover differs");
                        var done=new JsonObject();done.addProperty("case",mode);done.addProperty("passed",true);done.addProperty("nativeToggles",1);done.addProperty("trackingStarts",nativeTrackingStarts-trackingStartsAt);done.addProperty("trackingStops",nativeTrackingStops-trackingStopsAt);done.addProperty("closedTicks",ticks-phaseAt);done.addProperty("withdrawnSourceExact",true);var recovered=new JsonArray();trackingRecovered.forEach((slot,expected)->{var row=new JsonObject();row.addProperty("slot",slot);row.add("expected",stackJson(expected));row.add("observed",stackJson(player.getInventory().getItem(slot)));recovered.add(row);});done.add("recoveredItems",recovered);cases.add(done);phase="case-complete";phaseAt=ticks;
                    } else if(operation.equals("inspect-menu-refusal")) {
                        check(upgradeMenu && phase.equals("recovered") && ticks-phaseAt>=10 && toggles.size()-togglesAt==3 && !ParachuteState.deployed(player) && ((CanopySources.Owner)player).skyweave$canopyBinding()==null && ParachuteState.equipped(player).isEmpty(),"Loose assembly source/toggle refusal differs");
                        menuRefusalInspected=true;
                    } else if(operation.equals("transition")) {
                        check(lifecycle && phase.equals("opened") && ticks-phaseAt>=10,"Lifecycle transition before native opening");
                        lifecycleOld=player;lifecycleLevel=player.serverLevel();lifecycleGear=lifecycleSnapshot();phase="transitioning";phaseAt=ticks;
                        if(reconnect)phase="disconnecting-ready";
                        else if(mode.endsWith("dimension"))check(player.teleportTo(server.getLevel(net.minecraft.world.level.Level.NETHER),.5,210,.5,java.util.Set.of(),0,15),"Native dimension teleport refused");
                        else player.kill();
                    } else if (operation.equals("withdraw")) {
                        check(phase.equals("opened") || phase.equals("rig-added"), "Withdrawal outside open source");
                        if (mode.equals("both")) body().setStackInSlot(0, ItemStack.EMPTY);
                        else { check(mode.equals("backpack-bound"), "Wrong withdrawal case"); AttachmentUtils.getBackpackWrapper(player, AttachmentUtils.UPGRADES_ONLY.get()).getUpgrades().extractItem(0, 1, false); }
                        phase = "withdrawing"; phaseAt = ticks;
                    } else if (operation.equals("add-rig")) {
                        check(mode.equals("backpack-bound") && phase.equals("opened"), "Unexpected rig addition");
                        body().setStackInSlot(0, rig.copy()); phase = "rig-added"; phaseAt = ticks;
                    } else if (operation.equals("inspect-use")) {
                        check(actions && (phase.equals("ready") || phase.equals("opened")), "Use inspection outside action fixture");
                        boolean wing = mode.equals("wing-use");
                        var hand = mode.equals("backpack-use") ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND;
                        check(player.getItemInHand(hand).is(Items.TORCH) && player.getItemInHand(hand).getCount() == (wing ? 64 : 63), "Native Use torch debit differs: " + mode);
                        check(placements - placementsAt == (wing ? 0 : 1), "Native placement count differs: " + mode);
                        check(wing ? WingsuitState.flying(player) : ParachuteState.deployed(player) == !mode.equals("closed-rig-sneak-use"), "Movement mode changed during Use");
                        check(toggles.size() - togglesAt == (wing || mode.equals("closed-rig-sneak-use") ? 0 : 1), "SneakUse or unbound H toggled canopy");
                        phase = "used"; phaseAt = ticks;
                    } else if (operation.equals("complete-action")) {
                        check(actions && phase.equals("used") && !ParachuteState.deployed(player), "Action completed before retraction");
                        int expected = ongoing || mode.equals("wing-use") || mode.equals("closed-rig-sneak-use") || transitionUse && mode.startsWith("wing-") ? 0 : 2;
                        check(toggles.size() - togglesAt == expected, "Action native toggle count differs");
                        var done = new JsonObject(); done.addProperty("case", mode); done.addProperty("nativeToggles", expected);
                        done.addProperty("nativePlacements", placements - placementsAt); if (ongoing || transitionUse) done.addProperty("nativeItemFinishes", itemFinishes);
                        if (transitionUse) { check(!player.isUsingItem(), "Use still active at completion"); verifyUseEffects(); done.addProperty("arrows", arrows); done.addProperty("ammo", ammo()); done.addProperty("heldCount", player.getMainHandItem().getCount()); done.addProperty("heldDamage", player.getMainHandItem().getDamageValue()); done.addProperty("food", player.getFoodData().getFoodLevel()); }
                        done.addProperty("passed", true); cases.add(done); phase = "case-complete";
                    } else if (operation.equals("inspect-climb")) {
                        check(climbing && phase.equals("climb-ready") && climbTicks >= 20 && player.getY() - climbMoveY > .5,
                                "Original forward input did not produce native ladder ascent");
                        report.addProperty("climbRise/" + mode, player.getY() - climbMoveY);
                        phase = "walk-off"; phaseAt = ticks;
                    } else {
                        check(operation.equals("finish") && cases.size() == modes().size() && phase.equals("case-complete"), "Early canopy finish");
                        finished = true; phase = "complete"; report.addProperty("passed", true); write(); server.halt(false); return;
                    }
                }
            }
            if (player != null && !mode.equals("none") && !phase.equals("case-complete")) observe();
            write();
        } catch (Throwable failure) {
            failure.printStackTrace(); report.addProperty("error", failure.toString()); finished = true; write(); server.halt(false);
        }
    }
    private void begin(String name) {
        check(player != null && cases.size() < modes().size() && modes().get(cases.size()).equals(name)
                && (phase.equals("joined") || phase.equals("case-complete")), "Wrong next canopy case");
        if(tracking)check(trackingViewer!=null && !trackingViewer.hasDisconnected(),"Native viewer must join before source setup");
        if(trackingTransitions){viewerAway=false;trackingStartsAt=nativeTrackingStarts;trackingStopsAt=nativeTrackingStops;withdrawnSource=ItemStack.EMPTY;}
        mode = name; ParachuteState.reset(player); player.stopFallFlying(); player.setGameMode(GameType.SURVIVAL);
        rigCanopy = painted("blue_parachute"); packCanopy = painted("orange_parachute"); rig = item("parachutist:wingsuit");
        check(WingsuitRig.attach(rig, rigCanopy), "Native rig setup refused");
        setupName = "Canopy fixture " + mode + " " + sequence;
        if(lifecycle) {
            if(player.serverLevel()!=server.overworld())check(player.teleportTo(server.overworld(),.5,210,.5,java.util.Set.of(),0,15),"Native fixture return refused");
            player.setRespawnPosition(server.overworld().dimension(),new net.minecraft.core.BlockPos(0,210,0),0,true,false);
            dimensionEvents=0;deathEvents=0;respawnEvents=0;logoutEvents=0;loginEvents=0;lifecycleOld=null;
        }
        var bodyStack = (instruments?name.startsWith("rig-"):grappleCanopy!=null?name.startsWith("rig"):entityUse!=null?name.startsWith("rig"):lifecycle ? name.startsWith("rig-") : climbing ? !name.startsWith("backpack-") : transitionUse ? name.startsWith("rig-") : name.equals("rig") || name.equals("both") || actions && !name.equals("backpack-use") && !name.startsWith("wing-")) ? rig.copy() : item("parachutist:wingsuit");
        if (name.equals("exhausted-rig-ladder")) bodyStack.setDamageValue(bodyStack.getMaxDamage() - 1);
        bodyStack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal(setupName));
        // Queue native teleport before changed equipment; the client waits for the new named source, then new fall distance.
        if (climbing) for (int y = 101; y <= 200; y++) {
            player.serverLevel().setBlockAndUpdate(new net.minecraft.core.BlockPos(0, y, -1), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            player.serverLevel().setBlockAndUpdate(new net.minecraft.core.BlockPos(0, y, 0), net.minecraft.world.level.block.Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, net.minecraft.core.Direction.SOUTH));
        }
        player.connection.teleport(.5, upgradeMenu || presentation || entityUse!=null || instruments ? 400 : climbing || lifecycle ? 210 : 110, .5, climbing ? 180 : 0, climbing ? 0 : 15); player.setDeltaMovement(Vec3.ZERO); player.fallDistance = 0; player.setOnGround(false);
        if(!nativePouchControl)body().setStackInSlot(0, bodyStack);
        var backpack = item("travelersbackpack:standard");
        if ((!name.equals("rig") || trackingTransitions) && !nativePouchControl) BackpackWrapper.fromStack(backpack).getUpgrades().setStackInSlot(0, CanopyModule.create(packCanopy, item("travelersbackpack:blank_upgrade")));
        CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("back").orElseThrow().getStacks().setStackInSlot(0, backpack);
        check(!AttachmentUtils.getWearingBackpack(player).isEmpty(), "Native worn backpack authority missing");
        if(upgradeMenu) {
            player.getInventory().clearContent();
            var wrapper=BackpackWrapper.fromStack(backpack);
            var canopy=packCanopy.copy();canopy.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Menu canopy"));
            var blank=item("travelersbackpack:blank_upgrade");blank.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Menu blank"));
            menuOriginal=CanopyModule.create(canopy,blank);menuOriginal.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Menu upgrade"));
            wrapper.getUpgrades().setStackInSlot(0,menuOriginal.copy());
            menuSpare=CanopyModule.create(rigCanopy,item("travelersbackpack:blank_upgrade"));
            player.getInventory().setItem(9,menuSpare.copy());player.getInventory().setItem(10,new ItemStack(Items.STONE,16));
            check(wrapper.getStorage().insertItem(0,new ItemStack(Items.DIAMOND,7),false).isEmpty(),"Native menu cargo fixture refused");
            menuBody=bodyStack.copy();menuAdmissionChecked=false;menuRefusalInspected=false;
        }
        if (transitionUse) player.getInventory().clearContent();
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        if(nativePouchControl)player.setItemSlot(EquipmentSlot.CHEST,packCanopy.copy());
        if(upgradeMenu)menuArmor=player.getItemBySlot(EquipmentSlot.CHEST).copy();
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY); player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, ItemStack.EMPTY);
        if (actions && !ongoing && !transitionUse && !climbing) {
            for (int y = 65; y <= 115; y++) {
                player.serverLevel().setBlockAndUpdate(new net.minecraft.core.BlockPos(0, y, 3), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                player.serverLevel().setBlockAndUpdate(new net.minecraft.core.BlockPos(0, y, 4), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            }
            player.setItemInHand(name.equals("backpack-use") ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.TORCH, 64));
            placementsAt = placements;
        }
        if(instruments) {
            player.setItemSlot(EquipmentSlot.HEAD,ItemStack.EMPTY);
            var head=CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("head").orElseThrow().getStacks();head.setStackInSlot(0,ItemStack.EMPTY);
            var altimeter=item("parachutist:handheld_altimeter");var goggles=item("parachutist:parachutist_goggles");
            if(name.endsWith("-main") || name.endsWith("-hidden"))player.setItemSlot(EquipmentSlot.MAINHAND,altimeter);
            else if(name.endsWith("-off"))player.setItemSlot(EquipmentSlot.OFFHAND,altimeter);
            else if(name.endsWith("-helmet"))player.setItemSlot(EquipmentSlot.HEAD,goggles);
            else if(name.endsWith("-head")){check(head.isItemValid(0,goggles),"Native Head slot refused goggles");head.setStackInSlot(0,goggles);}
            for(int x=-8;x<=8;x++)for(int z=-8;z<=8;z++)player.serverLevel().setBlockAndUpdate(new net.minecraft.core.BlockPos(x,100,z),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            check(InstrumentEquipment.active(player)!=name.endsWith("-none"),"Server instrument source differs");
        }
        if(grappleCanopy!=null){player.connection.teleport(.5,160,.5,180,0);grappleCanopy.arrange(player);canopyJointTicks=0;if(grappleLanding!=null){player.connection.teleport(.5,160,.5,180,-80);if(marker.get("canopyLanding").getAsString().equals("hook-only"))body().setStackInSlot(0,ItemStack.EMPTY);grappleLanding.arrange(player);}}
        if(entityUse!=null)entityUse.arrange(player,name);
        if (ongoing) { player.getFoodData().setFoodLevel(5); player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.APPLE, 2)); }
        if (transitionUse) {
            check(!player.isUsingItem(), "Previous case retained native Use");
            player.getFoodData().setFoodLevel(5);
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(useItem(), mode.endsWith("bow") ? 1 : 2));
            player.getInventory().setItem(9, new ItemStack(Items.ARROW, 2));
            arrows = 0; itemFinishes = 0; useStartedAt = -1;
        }
        if (climbing) { climbTicks = 0; initialSuitDamage = bodyStack.getDamageValue(); check(!WingsuitState.flying(player), "Climb fixture started wing flight"); }
        if(presentation) {check(design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.PARACHUTIST_EQUIPMENT)!=nativePouchControl,"Wrong presentation equipment control");presentationGear=presentationSnapshot();}
        phase = "ready"; phaseAt = ticks; togglesAt = toggles.size(); first = null;
    }
    private void observe() {
        check(frames.size() < 2000, "Canopy journal bound exceeded");
        if (transitionUse || climbing) check(player.isAlive(), "Fixture actor died; inspect native deployment and movement before attributing failure");
        boolean open = ParachuteState.deployed(player); var binding = player instanceof CanopySources.Owner owner?owner.skyweave$canopyBinding():null;
        var frame = new JsonObject(); frame.addProperty("tick", ticks); frame.addProperty("case", mode); frame.addProperty("phase", phase);
        frame.addProperty("open", open); frame.addProperty("flying", WingsuitState.flying(player)); frame.addProperty("y", player.getY()); frame.addProperty("dy", player.getDeltaMovement().y);
        frame.addProperty("backpackSource", binding != null && binding.backpack()); frames.add(frame);
        if(instruments) {
            check(player.isAlive(),"Instrument descent actor died");
            if(phase.equals("ready") && open){first=binding;check(first!=null && first.backpack()==mode.startsWith("backpack-") && ParachuteState.fullyOpen(player),"Wrong native instrument canopy source");phase="opened";phaseAt=ticks;}
            else if(phase.equals("opened") && !open){check(binding==null && ticks-phaseAt>=30 && toggles.size()-togglesAt==2,"Instrument canopy retired early or with unexpected input");var done=new JsonObject();done.addProperty("case",mode);done.addProperty("openTicks",ticks-phaseAt);done.addProperty("nativeToggles",2);done.addProperty("backpackSource",first.backpack());done.addProperty("passed",true);cases.add(done);phase="case-complete";phaseAt=ticks;}
            else if(phase.equals("opened"))check(binding==first,"Instrument journey replaced bound canopy");
            frame.addProperty("instrumentActive",InstrumentEquipment.active(player));return;
        }
        if(presentation) {observePresentation(frame,open,binding);return;}
        if(grappleCanopy!=null){observeGrappleCanopy(open,binding);return;}
        if(entityUse!=null){
            if(mode.startsWith("wing"))check(!open && binding==null,"Wing entity action deployed canopy");
            else if(phase.equals("ready") && open){first=binding;check(first!=null && first.backpack()==mode.startsWith("backpack") && ParachuteState.fullyOpen(player),"Wrong entity action source");phase="opened";phaseAt=ticks;}
            else if(!phase.equals("ready") && !phase.equals("used"))check(open && binding==first,"Entity action changed original canopy source");
            return;
        }
        if(upgradeMenu) {observeMenu(frame,open,binding);return;}
        if(lifecycle) {observeLifecycle(frame,open,binding);return;}
        if (climbing) { observeClimbing(frame, open, binding); return; }
        if (transitionUse) { observeUse(frame, open, binding); return; }
        if (ongoing) {
            frame.addProperty("usingItem", player.isUsingItem()); frame.addProperty("heldCount", player.getMainHandItem().getCount()); frame.addProperty("food", player.getFoodData().getFoodLevel());
            if (phase.equals("ready") && WingsuitState.flying(player)) { check(sawUseStart, "Wing entry preceded real preflight Use start"); phase = "wing-entered"; phaseAt = ticks; report.addProperty("usingAtWingEntry", player.isUsingItem()); }
            if (phase.equals("wing-entered") && ticks - phaseAt >= 36) {
                check(WingsuitState.flying(player) && !open, "Ongoing-use control lost effective wing mode");
                check(!player.isUsingItem() && player.getMainHandItem().is(Items.APPLE) && player.getMainHandItem().getCount() == 2 && player.getFoodData().getFoodLevel() <= 5 && itemFinishes == 0,
                        "Preflight ordinary Use completed or continued in wing flight");
                phase = "used"; phaseAt = ticks;
            }
            return;
        }
        if (actions) {
            if (open && phase.equals("ready")) {
                check(!mode.equals("wing-use") && !mode.equals("closed-rig-sneak-use"), "Unexpected canopy deployment from ordinary Use or unbound key");
                first = binding; check(first != null && first.backpack() == mode.equals("backpack-use"), "Wrong action canopy source");
                check(ParachuteState.fullyOpen(player), "Action canopy did not open immediately"); phase = "opened"; phaseAt = ticks;
            }
            if (open) check(binding == first && ItemStack.matches(first.canopy(), ParachuteState.equipped(player)), "Action changed bound canopy");
            return;
        }
        if (phase.equals("ready") && open) {
            first = binding; check(first != null && first.backpack() == (mode.equals("backpack") || mode.equals("backpack-bound")), "Wrong initial source priority");
            check(ParachuteState.fullyOpen(player) && !player.isFallFlying(), "Native canopy did not open instantly/retire wing flag"); phase = "opened"; phaseAt = ticks;
        } else if ((phase.equals("opened") || phase.equals("rig-added")) && open) {
            check(binding == first && ItemStack.matches(ParachuteState.equipped(player), first.canopy()), "An open source changed or stacked");
        } else if (phase.equals("withdrawing") && !open) {
            check(binding == null, "Lost-source native retirement retained binding"); phase = "retracted"; phaseAt = ticks;
        } else if (phase.equals("retracted")) {
            if (open) {
                check(ticks - phaseAt >= 20 && binding != null && binding.backpack() == mode.equals("both"), "Early/incorrect source reentry or automatic failover"); phase = "reopened"; phaseAt = ticks;
            } else check(binding == null, "Closed source kept a binding");
        } else if ((phase.equals("opened") && (mode.equals("rig") || mode.equals("backpack")) || phase.equals("reopened")) && !open) {
            int expected = mode.equals("rig") || mode.equals("backpack") ? 2 : 3;
            check(toggles.size() - togglesAt == expected && binding == null, "Native toggle count/close differs");
            var done = new JsonObject(); done.addProperty("case", mode); done.addProperty("nativeToggles", expected); done.addProperty("passed", true); cases.add(done); phase = "case-complete";
        }
    }
    private net.neoforged.neoforge.items.IItemHandlerModifiable body() { return CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("body").orElseThrow().getStacks(); }
    private List<String> modes() { return instruments?List.of("rig-main","backpack-off","rig-helmet","backpack-head","rig-none","backpack-hidden"):grappleCanopy!=null?List.of(grappleProfile):entityUse!=null?CanopyEntityUseFixture.MODES:presentation ? nativePouchControl?List.of("native"):List.of("rig","backpack") : upgradeMenu ? MENU_CASES : lifecycle ? reconnect?RECONNECT_CASES:LIFECYCLE_CASES : climbing ? CLIMB_CASES : transitionUse ? USE_CASES : ongoing ? List.of("wing-ongoing-use") : actions ? ACTION_CASES : CASES; }
    private void observeGrappleCanopy(boolean open,CanopySources.Binding binding){
        boolean wing=WingsuitState.flying(player);if(grappleLanding==null || player.isAlive())grappleCanopy.tick(player,open || wing);var hook=grappleCanopy.snapshot(player);boolean attached=hook.get("attached").getAsBoolean();
        if(grappleLanding!=null){
            String observed=grappleLanding.observe(ticks,grappleCanopy,toggles.size()-togglesAt);
            if(!observed.equals(phase)){phase=observed;phaseAt=ticks;}
            if(phase.equals("landed")){var done=grappleLanding.result(toggles.size()-togglesAt);done.addProperty("case",mode);cases.add(done);phase="case-complete";phaseAt=ticks;}
            return;
        }
        if(phase.equals("ready") && wing){check(grappleProfile.equals("backpack-wing-first") && !open,"Unexpected wing start");phase="wing-ready";phaseAt=ticks;}
        if((phase.equals("ready") || phase.equals("wing-ready")) && open){check(binding!=null && binding.backpack()==grappleProfile.startsWith("backpack") && ParachuteState.fullyOpen(player) && !wing,"Wrong canopy source/wing handoff");first=binding;phase="canopy-ready";phaseAt=ticks;}
        if(open && attached)canopyJointTicks++;
        if(phase.equals("canopy-ready") && canopyJointTicks>=8){phase="joint-ready";phaseAt=ticks;}
        if(phase.equals("joint-ready") && hook.get("detached").getAsBoolean()){phase="detached-ready";phaseAt=ticks;}
        if(phase.equals("canopy-ready") || phase.equals("joint-ready") || phase.equals("detached-ready")){
            if(open)check(binding==first && ItemStack.matches(binding.canopy(),ParachuteState.equipped(player)) && !wing,"Grapple replaced/deployed a second canopy or entered wingsuit mode");
            else {check(phase.equals("detached-ready") && binding==null && toggles.size()-togglesAt==2,"Early hook canopy retirement");phase="closed";phaseAt=ticks;}
        }else if(phase.equals("closed")){
            if(open){check(ticks-phaseAt>=6 && binding!=null && binding!=first && ItemStack.matches(binding.canopy(),first.canopy()),"Invalid fresh-H source reentry");phase="reopened";phaseAt=ticks;}
            else check(binding==null,"Closed canopy retained binding");
        }else if(phase.equals("reopened") && open){check(binding!=null && ItemStack.matches(binding.canopy(),first.canopy()) && !wing,"Fresh-H canopy changed after native detach");}
        else if(phase.equals("reopened") && !open){
            check(binding==null && ticks-phaseAt>=8 && toggles.size()-togglesAt==4 && canopyJointTicks>=8,"Final canopy hook source retirement differs");
            check(hook.get("down").getAsInt()==1 && hook.get("up").getAsInt()==1 && hook.get("downReturns").getAsInt()==1 && hook.get("upReturns").getAsInt()==1 && !hook.get("hookAlive").getAsBoolean(),"Native hook callbacks duplicated or retained");
            var done=hook.deepCopy();done.addProperty("case",mode);done.addProperty("passed",true);done.addProperty("nativeCanopyToggles",4);done.addProperty("canopyJointTicks",canopyJointTicks);done.addProperty("finalWingsuitDamage",WingsuitState.equipped(player).getDamageValue());cases.add(done);phase="case-complete";phaseAt=ticks;
        }
    }
    private net.minecraft.nbt.CompoundTag presentationSnapshot() {
        var tag=new net.minecraft.nbt.CompoundTag();var lookup=player.registryAccess();
        tag.put("chest",player.getItemBySlot(EquipmentSlot.CHEST).saveOptional(lookup));
        tag.put("back",CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("back").orElseThrow().getStacks().getStackInSlot(0).saveOptional(lookup));
        CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("body").ifPresent(body->tag.put("body",body.getStacks().getStackInSlot(0).saveOptional(lookup)));return tag;
    }
    private void observePresentation(JsonObject frame,boolean open,CanopySources.Binding binding) {
        check(player.isAlive() && !WingsuitState.flying(player) && presentationGear.equals(presentationSnapshot()),"Presentation changed actor/gear/native movement");
        if(trackingTransitions && !phase.equals("ready") && !phase.equals("opened")) {
            if(phase.equals("tracking-away") || phase.equals("tracking-returning"))check(open && binding==first && ItemStack.matches(first.canopy(),ParachuteState.equipped(player)),"Tracking changed native source/flight");
            else if(phase.equals("tracking-withdrawing") && !open){check(binding==null && toggles.size()-togglesAt==1,"Native source loss retained binding or issued a toggle");phase="tracking-retired";phaseAt=ticks;}
            else if(phase.equals("tracking-retired"))check(!open && binding==null && trackingRecovered.entrySet().stream().allMatch(e->ItemStack.matches(player.getInventory().getItem(e.getKey()),e.getValue())),"Source loss resumed or lost withdrawn equipment");
            return;
        }
        if(phase.equals("ready") && open) {
            check(ParachuteState.fullyOpen(player) && (nativePouchControl?binding==null:binding!=null && binding.backpack()==mode.equals("backpack")),"Wrong native render source/control");
            first=binding;phase="opened";phaseAt=ticks;
        }else if(phase.equals("opened") && open)check(nativePouchControl?binding==null:binding==first && ItemStack.matches(first.canopy(),ParachuteState.equipped(player)),"Rendering changed bound source");
        else if(phase.equals("opened") && !open) {
            check(binding==null && toggles.size()-togglesAt==2,"Presentation close differs");
            var done=new JsonObject();done.addProperty("case",mode);done.addProperty("passed",true);done.addProperty("nativeToggles",2);done.addProperty("gearExact",true);cases.add(done);phase="case-complete";phaseAt=ticks;
        }
    }
    private com.tiviacz.travelersbackpack.inventory.BackpackWrapper menuWrapper() {return AttachmentUtils.getBackpackWrapper(player,AttachmentUtils.LOAD_ALL.get());}
    private boolean menuModuleMatches(ItemStack stack) {
        if(stack.isEmpty() || menuOriginal.isEmpty())return false;
        var a=stack.copy();var b=menuOriginal.copy();
        // The native removal owner explicitly closes its UI tab component.
        a.remove(com.tiviacz.travelersbackpack.init.ModDataComponents.TAB_OPEN.get());b.remove(com.tiviacz.travelersbackpack.init.ModDataComponents.TAB_OPEN.get());
        return ItemStack.matches(a,b);
    }
    private int inventoryMatching(ItemStack expected) {
        int count=0;for(var stack:player.getInventory().items)if(ItemStack.isSameItemSameComponents(stack,expected))count+=stack.getCount();return count;
    }
    private void observeMenu(JsonObject frame,boolean open,CanopySources.Binding binding) {
        check(player.isAlive(),"Native menu actor died before completion");
        var wrapper=menuWrapper();check(wrapper!=null,"Native worn backpack missing");var installed=wrapper.getUpgrades().getStackInSlot(0);
        check(player.isAlive() && ItemStack.matches(menuBody,body().getStackInSlot(0)) && ItemStack.matches(menuArmor,player.getItemBySlot(EquipmentSlot.CHEST)),"Native menu altered actor/Body/Chest");
        check(wrapper.getStorage().getStackInSlot(0).is(Items.DIAMOND) && wrapper.getStorage().getStackInSlot(0).getCount()==7,"Native menu changed unrelated cargo");
        check(wrapper.getUpgrades().getSlots()==2 && wrapper.getUpgrades().getStackInSlot(1).isEmpty(),"Native menu changed capacity/second upgrade slot");
        frame.addProperty("menuOpen",player.containerMenu instanceof com.tiviacz.travelersbackpack.inventory.menu.BackpackBaseMenu);
        frame.addProperty("installed",!installed.isEmpty());frame.addProperty("bindingPresent",binding!=null);
        if(player.containerMenu instanceof com.tiviacz.travelersbackpack.inventory.menu.BackpackBaseMenu menu && !menuAdmissionChecked) {
            check(menu.upgradeSlot.size()==2 && !menu.upgradeSlot.get(1).mayPlace(menuSpare) && !menu.upgradeSlot.get(1).mayPlace(new ItemStack(Items.STONE)),"Native actual menu admits duplicate/foreign upgrade");
            menuAdmissionChecked=true;report.addProperty("nativeMenuDuplicateForeignAdmissionRefused",true);
        }
        if(phase.equals("ready") && open) {first=binding;check(first!=null && first.backpack() && ParachuteState.fullyOpen(player),"Wrong menu source");phase="opened";phaseAt=ticks;}
        else if(phase.equals("opened") && installed.isEmpty()) {phase="removing";phaseAt=ticks;}
        else if(phase.equals("removing") && ticks-phaseAt>=2) {check(!open && binding==null && installed.isEmpty(),"Native menu removal retained canopy source");phase="removed";phaseAt=ticks;}
        else if(phase.equals("removed") && !installed.isEmpty()) {
            check(menuModuleMatches(installed) && wrapper.getUpgrade(design.inherent.skyweavecompat.parachutist.backpack.CanopyUpgrade.class).isPresent(),"Native menu failed exact upgrade reinsertion");
            check(!open && binding==null,"Reinsertion automatically deployed canopy");phase="reinstalled";phaseAt=ticks;
        } else if(phase.equals("reinstalled")) {
            if(open) {check(ticks-phaseAt>=20 && binding!=null && binding.backpack() && ItemStack.matches(binding.canopy(),first.canopy()),"Early/changed menu canopy reentry");phase="reopened";phaseAt=ticks;}
            else check(binding==null,"Closed menu source retained binding");
        } else if(phase.equals("reopened") && !open) {
            check(binding==null && toggles.size()-togglesAt==3,"Menu source final close differs");phase="closed";phaseAt=ticks;
        } else if(phase.equals("closed") && installed.isEmpty()) {phase="recovering";phaseAt=ticks;}
        else if(phase.equals("recovering") && player.containerMenu.getCarried().isEmpty()
                && inventoryMatching(CanopyModule.blank(menuOriginal))==1 && inventoryMatching(CanopyModule.canopy(menuOriginal))==1) {
            check(!open && binding==null && installed.isEmpty(),"Recovery retained flight source");phase="recovered";phaseAt=ticks;
        } else if(phase.equals("recovered") && menuRefusalInspected && toggles.size()-togglesAt==3 && ticks-phaseAt>=10) {
            check(!open && binding==null && ParachuteState.equipped(player).isEmpty() && menuAdmissionChecked,"Loose recovered assembly granted flight");
            var done=new JsonObject();done.addProperty("case",mode);done.addProperty("passed",true);done.addProperty("nativeToggles",3);done.addProperty("clientNoSourceToggleNotSent",true);done.addProperty("nativeMenuRemovalReinsertionRecovery",true);done.addProperty("cargo",7);check(ItemStack.matches(menuSpare,player.getInventory().getItem(9)) && player.getInventory().getItem(10).is(Items.STONE) && player.getInventory().getItem(10).getCount()==16,"Menu altered spare/foreign inventory");cases.add(done);phase="case-complete";
        }
    }
    private void checkClosedLifecycle() {
        check(!ParachuteState.deployed(player) && ((CanopySources.Owner)player).skyweave$canopyBinding()==null,"Native lifecycle reset retained canopy/source");
    }
    private net.minecraft.nbt.CompoundTag lifecycleSnapshot() {
        var tag=new net.minecraft.nbt.CompoundTag();var lookup=player.registryAccess();
        tag.put("body",body().getStackInSlot(0).saveOptional(lookup));
        tag.put("back",CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("back").orElseThrow().getStacks().getStackInSlot(0).saveOptional(lookup));
        tag.put("chest",player.getItemBySlot(EquipmentSlot.CHEST).saveOptional(lookup));return tag;
    }
    private void observeLifecycle(JsonObject frame,boolean open,CanopySources.Binding binding) {
        frame.addProperty("dimension",player.level().dimension().location().toString());frame.addProperty("alive",player.isAlive());
        frame.addProperty("bindingPresent",binding!=null);frame.addProperty("dimensionEvents",dimensionEvents);frame.addProperty("deathEvents",deathEvents);frame.addProperty("respawnEvents",respawnEvents);frame.addProperty("logoutEvents",logoutEvents);frame.addProperty("loginEvents",loginEvents);
        if(phase.equals("ready") && open) {
            first=binding;check(first!=null && first.backpack()==mode.startsWith("backpack-") && ParachuteState.fullyOpen(player),"Wrong initial lifecycle source");phase="opened";phaseAt=ticks;
        } else if(phase.equals("opened")) {
            check(open && binding==first && ItemStack.matches(binding.canopy(),ParachuteState.equipped(player)),"Open lifecycle source changed before transition");
        } else if(phase.equals("lifecycle-settling")) {
            checkClosedLifecycle();check(player.isAlive() && player.connection.player==player && lifecycleGear.equals(lifecycleSnapshot()),"Native lifecycle lost gear/current actor");
            check(dimensionEvents==(mode.endsWith("dimension")?1:0) && deathEvents==(mode.endsWith("death")?1:0) && respawnEvents==deathEvents,"Missing/extra lifecycle event");
            check(logoutEvents==(reconnect?1:0) && loginEvents==logoutEvents,"Missing/extra reconnect event");
            if(ticks-phaseAt>=20)phase="lifecycle-closed";
        } else if(phase.equals("lifecycle-closed")) {
            if(open) {
                check(binding!=null && binding!=first && binding.backpack()==first.backpack() && ItemStack.matches(binding.canopy(),first.canopy()),"Lifecycle reentry changed bound payload");
                phase="reopened";phaseAt=ticks;
            } else checkClosedLifecycle();
        } else if(phase.equals("reopened")) {
            if(open)check(binding!=null && ItemStack.matches(binding.canopy(),first.canopy()),"Reopened lifecycle source changed");
            else {
                check(binding==null && toggles.size()-togglesAt==3,"Lifecycle final close/toggles differ");
                var done=new JsonObject();done.addProperty("case",mode);done.addProperty("passed",true);done.addProperty("nativeToggles",3);
                done.addProperty("dimensionEvents",dimensionEvents);done.addProperty("deathEvents",deathEvents);done.addProperty("respawnEvents",respawnEvents);done.addProperty("logoutEvents",logoutEvents);done.addProperty("loginEvents",loginEvents);done.addProperty("preservedGear",lifecycleGear.toString());
                cases.add(done);phase="case-complete";
            }
        }
    }
    private void observeClimbing(JsonObject frame, boolean open, CanopySources.Binding binding) {
        boolean onLadder = player.onClimbable(); frame.addProperty("onClimbable", onLadder); frame.addProperty("bindingPresent", binding != null); frame.addProperty("suitDamage", body().getStackInSlot(0).getDamageValue());
        check(!WingsuitState.flying(player) && body().getStackInSlot(0).getDamageValue() == initialSuitDamage, "Canopy climb started wing flight or altered native suit wear");
        if (phase.equals("ready") && open) {
            first = binding; check(first != null && first.backpack() == mode.startsWith("backpack-") && ParachuteState.fullyOpen(player), "Wrong instant climb canopy source"); phase = "opened"; phaseAt = ticks;
        } else if (phase.equals("opened") && onLadder) { phase = "contact"; phaseAt = ticks; }
        else if (phase.equals("contact") && ticks - phaseAt >= 2) {
            check(onLadder && !open && binding == null, "Connected canopy retained deployment during native climbing"); phase = "climbing"; phaseAt = ticks;
        } else if (phase.equals("climbing") && ticks - phaseAt >= 20) {
            check(climbTicks >= 20 && onLadder && !open && binding == null, "Native ladder ownership/stow window incomplete"); climbMoveY = player.getY(); phase = "climb-ready"; phaseAt = ticks;
        } else if (phase.equals("walk-off") && !onLadder && player.fallDistance > .05f) { phase = "freefall"; phaseAt = ticks; }
        else if (phase.equals("freefall") && open) {
            check(ticks - phaseAt >= 20 && !onLadder && binding != null && binding.backpack() == first.backpack() && ItemStack.matches(binding.canopy(), first.canopy()), "Early/incorrect ladder reentry or automatic deployment"); phase = "reopened"; phaseAt = ticks;
        } else if (phase.equals("reopened") && !open) {
            check(binding == null && toggles.size() - togglesAt == 3, "Ladder reentry final close/binding differs");
            var row = new JsonObject(); row.addProperty("case", mode); row.addProperty("climbTicks", climbTicks); row.addProperty("nativeToggles", 3); row.addProperty("suitDamageBefore", initialSuitDamage); row.addProperty("suitDamageAfter", body().getStackInSlot(0).getDamageValue()); row.addProperty("passed", true); cases.add(row); phase = "case-complete";
        }
        if (onLadder) climbTicks++;
        if (phase.equals("climbing") || phase.equals("climb-ready") || phase.equals("walk-off") || phase.equals("freefall")) check(!open && binding == null, "Closed ladder source resumed without fresh native input");
    }
    private Item useItem() { return mode.endsWith("bow") ? Items.BOW : Items.APPLE; }
    private int ammo() { return player.getInventory().countItem(Items.ARROW); }
    private void useEvent(String kind, int duration, boolean canceled) {
        check(useEvents.size() < 128, "Native Use event journal bound exceeded");
        var row = new JsonObject(); row.addProperty("case", mode); row.addProperty("tick", ticks); row.addProperty("kind", kind); row.addProperty("duration", duration); row.addProperty("canceled", canceled);
        row.addProperty("wing", WingsuitState.flying(player)); row.addProperty("canopy", ParachuteState.deployed(player)); useEvents.add(row); report.add("useEvents", useEvents);
    }
    private void verifyUseEffects() {
        boolean wing = mode.startsWith("wing-"), bow = mode.endsWith("bow");
        check(player.getMainHandItem().is(useItem()), "Native transition held item changed");
        check(arrows == (bow && !wing ? 1 : 0) && ammo() == (bow && !wing ? 1 : 2), "Native arrow/ammo effects differ");
        check(player.getMainHandItem().getDamageValue() == (bow && !wing ? 1 : 0), "Native bow wear differs");
        check(player.getMainHandItem().getCount() == (bow || !wing ? 1 : 2) && itemFinishes == (!bow && !wing ? 1 : 0), "Native item count/finish differs");
        check(player.getFoodData().getFoodLevel() == (!bow && !wing ? 9 : 5), "Native food effect differs");
    }
    private void observeUse(JsonObject frame, boolean open, CanopySources.Binding binding) {
        frame.addProperty("usingItem", player.isUsingItem()); frame.addProperty("usingTicks", player.getTicksUsingItem()); frame.addProperty("heldCount", player.getMainHandItem().getCount()); frame.addProperty("food", player.getFoodData().getFoodLevel()); frame.addProperty("arrows", arrows); frame.addProperty("ammo", ammo());
        boolean wing = mode.startsWith("wing-"), bow = mode.endsWith("bow");
        if (!wing && open) {
            if (first == null) first = binding;
            check(binding != null && binding == first && binding.backpack() == mode.startsWith("backpack-") && ItemStack.matches(binding.canopy(), ParachuteState.equipped(player)), "Sustained Use changed canopy source");
            check(ParachuteState.fullyOpen(player) && !WingsuitState.flying(player), "Sustained Use lost effective canopy mode");
        }
        if (!wing && phase.equals("ready") && open) { phase = "opened"; phaseAt = ticks; }
        if (!wing && phase.equals("opened") && player.isUsingItem()) { check(useStartedAt >= 0, "Native Use start event absent"); phase = "using"; phaseAt = ticks; }
        if (wing && phase.equals("ready") && player.isUsingItem() && player.getTicksUsingItem() >= 20) { check(useStartedAt >= 0 && !WingsuitState.flying(player), "Bow charge did not precede flight"); phase = "charged"; phaseAt = ticks; }
        if (wing && phase.equals("charged") && WingsuitState.flying(player)) { phase = "wing-entered"; phaseAt = ticks; }
        if (wing && phase.equals("wing-entered") && ticks - phaseAt >= 36) {
            check(WingsuitState.flying(player) && !open && !player.isUsingItem(), "Charged item continued or lost wing flight"); verifyUseEffects(); phase = "used"; phaseAt = ticks;
        }
        if (!wing && phase.equals("using") && bow && player.getTicksUsingItem() >= 20) { check(open, "Bow charge lost canopy"); phase = "charged"; phaseAt = ticks; }
        if (!wing && (phase.equals("using") && !bow && ticks - useStartedAt >= 36 || phase.equals("charged") && bow && !player.isUsingItem() && arrows == 1)) {
            check(open, "Native Use completed outside canopy mode"); verifyUseEffects(); phase = "used"; phaseAt = ticks;
        }
    }
    private ItemStack painted(String name) {
        var input = CraftingInput.of(3, 1, List.of(item("parachutist:" + name), new ItemStack(name.startsWith("blue") ? Items.RED_DYE : Items.CYAN_DYE), new ItemStack(name.startsWith("blue") ? Items.YELLOW_DYE : Items.GREEN_DYE)));
        return server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, server.overworld()).orElseThrow().value().assemble(input, server.registryAccess());
    }
    private static ItemStack item(String name) { var value = BuiltInRegistries.ITEM.get(ResourceLocation.parse(name)); check(value != Items.AIR, "Missing fixture item " + name); return new ItemStack(value); }
    private void write() {
        try {
            var state = new JsonObject(); state.addProperty("sequence", sequence); state.addProperty("case", mode); state.addProperty("phase", phase); state.addProperty("phaseTicks", ticks - phaseAt); state.addProperty("completed", cases.size()); state.addProperty("setupName", setupName);
            if(player!=null && player.isAlive() && upgradeMenu && !menuOriginal.isEmpty()) {
                var wrapper=menuWrapper();state.addProperty("tick",ticks);state.addProperty("fallDistance",player.fallDistance);state.addProperty("menuOpen",player.containerMenu instanceof com.tiviacz.travelersbackpack.inventory.menu.BackpackBaseMenu);
                state.add("cursor",stackJson(player.containerMenu.getCarried()));state.add("module",stackJson(wrapper.getUpgrades().getStackInSlot(0)));
                state.add("expectedModule",stackJson(menuOriginal));state.add("blank",stackJson(CanopyModule.blank(menuOriginal)));state.add("assembly",stackJson(CanopyModule.canopy(menuOriginal)));
                state.addProperty("moduleSlot",-1);for(int i=0;i<player.getInventory().items.size();i++)if(menuModuleMatches(player.getInventory().getItem(i)))state.addProperty("moduleSlot",i);
                state.addProperty("blankCount",inventoryMatching(CanopyModule.blank(menuOriginal)));state.addProperty("assemblyCount",inventoryMatching(CanopyModule.canopy(menuOriginal)));
            }
            if(tracking) {state.addProperty("nativeTrackingStarts",nativeTrackingStarts-trackingStartsAt);state.addProperty("nativeTrackingStops",nativeTrackingStops-trackingStopsAt);state.addProperty("viewerAway",viewerAway);state.addProperty("actualPlayerCount",server.getPlayerCount());if(trackingViewer!=null)state.addProperty("viewerUuid",trackingViewer.getUUID().toString());}
            if(player!=null && presentation) {state.addProperty("fallDistance",player.fallDistance);state.addProperty("uuid",player.getUUID().toString());state.addProperty("entityId",player.getId());}
            if(player!=null && lifecycle) {state.addProperty("dimension",player.level().dimension().location().toString());state.addProperty("alive",player.isAlive());state.addProperty("fallDistance",player.fallDistance);state.addProperty("bindingPresent",((CanopySources.Owner)player).skyweave$canopyBinding()!=null);}
            if (player != null) { state.addProperty("open", ParachuteState.deployed(player)); state.add("canopy", ItemStack.OPTIONAL_CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, player.registryAccess()), ParachuteState.equipped(player)).getOrThrow()); }
            if(player!=null && instruments){state.addProperty("fallDistance",player.fallDistance);state.addProperty("nativeActorTick",player.tickCount);state.addProperty("nativeLastToggle",player.getPersistentData().getInt("parachutist.last_toggle"));state.addProperty("nativeInvalidEnvironment",ParachuteState.invalidEnvironment(player));}
            if(player!=null && grappleCanopy!=null){state.add("grapple",grappleCanopy.snapshot(player));state.addProperty("pitch",player.getXRot());state.addProperty("yaw",player.getYRot());state.addProperty("canopyJointTicks",canopyJointTicks);state.addProperty("flying",WingsuitState.flying(player));state.addProperty("fallDistance",player.fallDistance);}
            if(player!=null && entityUse!=null){state.add("entityUse",entityUse.state());state.addProperty("flying",WingsuitState.flying(player));state.addProperty("fallDistance",player.fallDistance);}
            if (player != null && actions) { state.addProperty("flying", WingsuitState.flying(player)); state.addProperty("sneaking", player.isShiftKeyDown()); state.addProperty("nativeToggles", toggles.size() - togglesAt); state.addProperty("placements", placements - placementsAt); }
            if (player != null && (ongoing || transitionUse)) { state.addProperty("usingItem", player.isUsingItem()); state.addProperty("usingTicks", player.getTicksUsingItem()); state.addProperty("heldCount", player.getMainHandItem().getCount()); state.addProperty("heldDamage", player.getMainHandItem().getDamageValue()); state.addProperty("food", player.getFoodData().getFoodLevel()); state.addProperty("fallDistance", player.fallDistance); state.addProperty("health", player.getHealth()); }
            if (player != null && climbing) { state.addProperty("onClimbable", player.onClimbable()); state.addProperty("fallDistance", player.fallDistance); state.addProperty("y", player.getY()); state.addProperty("health", player.getHealth()); }
            atomic(root.resolve("canopy-state.json"), state);
            report.add("frames", frames); report.add("cases", cases); report.add("nativeToggles", toggles); report.add("state", state); atomic(root.resolve("wingsuit-server-trace.json"), report);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
    private JsonElement stackJson(ItemStack value) {return ItemStack.OPTIONAL_CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,player.registryAccess()),value).getOrThrow();}
    private static void atomic(Path path, JsonObject value) throws Exception { var pending = path.resolveSibling(path.getFileName() + ".pending"); Files.writeString(pending, value.toString()); Files.move(pending, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
    private static String hash(Path path) throws Exception { return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))); }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
