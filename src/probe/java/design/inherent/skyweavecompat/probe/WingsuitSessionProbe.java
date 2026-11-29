/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import top.theillusivec4.curios.api.CuriosApi;

/** Read-only native operation journal plus explicit owned-fixture arrangement; never a shipping adapter. */
public final class WingsuitSessionProbe {
    private static WingsuitSessionProbe active;
    private final Path root;
    private final JsonObject report = new JsonObject();
    private final JsonArray trace = new JsonArray();
    private final JsonArray cases = new JsonArray();
    private final IdentityHashMap<ItemStack, Integer> sources = new IdentityHashMap<>();
    private final IdentityHashMap<Object, Integer> episodes = new IdentityHashMap<>();
    private MinecraftServer server;
    private ServerPlayer player;
    private ServerPlayer trackingViewer;
    private boolean tracking;
    private Path trackingViewerRoot;
    private String phase = "await-join", mode = "none";
    private int sequence, startedAt, worldTicks, starts, movements, fallEvents, sourceCounter;
    private boolean flew, exhausted, finished, protection, climbing;
    private boolean wingsuitPolicy, drinkRemoval, flightCorrection, corrected, requestingCorrection;
    private boolean flightLifetime, lifetimeTransition;
    private ItemStack retainedSuit;
    private GrappleWingFixture grappleWing;
    private java.util.List<String> modeNames;
    private int lastPhysicsTick = -1, nativeCorrections, correctionsAfterStart;
    private boolean expectClimbingRetirement;
    private int climbTicks, flyingClimbTicks;
    private int cancelledFalls, fallResults;
    private JsonObject current;
    private ItemStack expectedBack, expectedChest, previousSource;
    private boolean arrangingCorrection;

    WingsuitSessionProbe() {
        try {
            root = Path.of(System.getProperty("neighbors.probe.wingsuitRoot")).toRealPath();
            var marker = JsonParser.parseString(Files.readString(root.resolve("wingsuit-client-fixture.json"))).getAsJsonObject();
            check(marker.get("owner").getAsString().equals("skyweave-wingsuit-session"), "Wrong session fixture owner");
            protection = marker.has("safeLanding") && marker.get("safeLanding").getAsBoolean();
            wingsuitPolicy = marker.get("wingsuitOnly").getAsBoolean(); drinkRemoval = marker.get("drinkRemoval").getAsBoolean();
            var policyInputs = marker.getAsJsonObject("policyDataInputs");
            check(policyInputs.get("parachutist-equipment.zip").getAsString().equals("899ebae03ca03509c53ed104f5f00c7dd657bda8534a22ef5f313699d0843eda")
                    && policyInputs.get("parachutist-red-bull-removal.zip").getAsString().equals("0937d43af99a7e28e3770e3550379e98e59f0955024c0ee9ded5d96890c4c069"), "Wrong declared current flight policy inputs");
            for (var pair : java.util.Map.of("skyweave_compat", "productSha256", "parachutist", "providerSha256").entrySet()) {
                var path = net.neoforged.fml.ModList.get().getModFileById(pair.getKey()).getFile().getFilePath();
                check(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))).equals(marker.get(pair.getValue()).getAsString()), "Loaded server archive differs: " + pair.getKey());
            }
            report.add("marker", marker);
            tracking=marker.has("trackingRole") && marker.get("trackingRole").getAsString().equals("primary");
            if(tracking){
                trackingViewerRoot=Path.of(marker.get("trackingPeerRoot").getAsString()).toRealPath();
                var peer=JsonParser.parseString(Files.readString(trackingViewerRoot.resolve("wingsuit-client-fixture.json"))).getAsJsonObject();
                check(peer.get("trackingRole").getAsString().equals("viewer") && peer.get("trackingNonce").equals(marker.get("trackingNonce"))
                        && Path.of(peer.get("trackingPeerRoot").getAsString()).toRealPath().equals(root) && peer.get("tcpPort").equals(marker.get("tcpPort")),"Unmatched native tracking pair");
                report.addProperty("trackingScope","Original primary input with a second actual TCP spectator; native tracking/equipment packets, no synthetic player spawn");
            }
            climbing = marker.has("climbing") && marker.get("climbing").getAsBoolean();
            expectClimbingRetirement = marker.has("expectClimbingRetirement") && marker.get("expectClimbingRetirement").getAsBoolean();
            flightCorrection = marker.has("flightCorrection") && marker.get("flightCorrection").getAsBoolean();
            flightLifetime = marker.has("flightLifetime") && marker.get("flightLifetime").getAsBoolean();
            modeNames = climbing ? java.util.List.of("ladder-jump", "flight-into-ladder") : flightCorrection
                    ? java.util.List.of("never-flew", "severe-flight", "post-flight-walkoff", "corrected-after-flight", "exhausted-after-flight")
                    : java.util.List.of("never-flew", "severe-flight", "post-flight-walkoff", "exhausted-after-flight");
            if (marker.has("flightEarlyPacket") && marker.get("flightEarlyPacket").getAsBoolean()) { var modes = new java.util.ArrayList<>(modeNames); modes.add(1, "early-packet-flight"); modeNames = java.util.List.copyOf(modes); }
            if (flightLifetime) { var modes = new java.util.ArrayList<>(modeNames); modes.addAll(java.util.List.of("removed-after-flight", "replaced-after-flight", "native-stop-after-flight")); modeNames = java.util.List.copyOf(modes); }
            if (marker.has("grappleWing") && marker.get("grappleWing").getAsBoolean()) { modeNames=java.util.List.of("wing-grapple-detach"); grappleWing=new GrappleWingFixture(marker.has("grappleVariant")?marker.get("grappleVariant").getAsString():"single", marker.has("grapplePermission")?marker.get("grapplePermission").getAsString():"none"); }
            if (!climbing) check(marker.get("flightCaseCount").getAsInt() == modeNames.size(), "Wrong current Body flight case roster");
            report.addProperty("climbing", climbing);
            check(!protection, "Custom safe landing is retired from the current candidate");
            check(wingsuitPolicy == design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.PARACHUTIST_EQUIPMENT)
                    && drinkRemoval == design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.PARACHUTIST_RED_BULL), "Actual server data policies differ");
            report.addProperty("safeLanding", protection);
        } catch (Exception e) { throw new IllegalStateException("Refusing unmarked wingsuit session", e); }
        report.addProperty("scope", climbing
                ? "Real integrated or loopback native ladder Jump and flight-into-ladder journal; owned Body-suit survival fixture, no inherited landing or custom-rope acceptance"
                : "Real integrated or loopback native jump/start/movement/fall; Body suit with independent Back backpack/Chest armor, survival/maxhealth100. Same-source post-landing walkoff has no teleport/equipment reset. No hooks/tracked rendering/disk acceptance.");
        report.addProperty("schema", 1);
        if (grappleWing != null) report.add("scope", report.getAsJsonObject("marker").get("scope"));
        report.add("trace", trace); report.add("cases", cases);
        active = this;
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            if (!event.getServer().isDedicatedServer()) return;
            try {
                var marker = JsonParser.parseString(Files.readString(root.resolve("wingsuit-client-fixture.json"))).getAsJsonObject();
                var processRoot = net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().toRealPath();
                var owned = JsonParser.parseString(Files.readString(processRoot.resolve("owned-startup-fixture.json"))).getAsJsonObject();
                check(owned.get("owner").getAsString().equals("startup_probe.py")
                        && owned.get("artifactSha256").equals(marker.get("productSha256")), "Unmatched dedicated fixture root/product");
                check(event.getServer().getPort() == marker.get("tcpPort").getAsInt(), "Dedicated loopback fixture port mismatch");
                report.addProperty("dedicatedRoot", processRoot.toString());
                report.addProperty("dedicatedPort", event.getServer().getPort());
                report.addProperty("owoDebug", (Boolean)Class.forName("io.wispforest.owo.Owo").getField("DEBUG").get(null));
                var enabled = Class.forName("io.wispforest.owo.network.OwoHandshake").getDeclaredField("ENABLED");
                enabled.setAccessible(true);
                report.addProperty("owoHandshakeEnabled", enabled.getBoolean(null));
                check(enabled.getBoolean(null), "Native library handshake checks must be enabled");
                atomic(root.resolve("wingsuit-server-bootstrap.json"), report);
            } catch (Exception e) { throw new IllegalStateException("Refusing unmarked dedicated wingsuit server", e); }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (!(event.getEntity() instanceof ServerPlayer joined)) return;
            if(tracking && joined.getGameProfile().getName().equals("E0WingViewer")){
                check(trackingViewer==null && !joined.connection.getConnection().isMemoryConnection(),"Duplicate/nonTCP tracking viewer");
                trackingViewer=joined;joined.setGameMode(GameType.SPECTATOR);joined.connection.teleport(.5,162,-6.5,0,15);
                report.addProperty("trackingViewerUuid",joined.getUUID().toString());report.addProperty("trackingViewerMemoryConnection",false);write();return;
            }
            check(joined.getGameProfile().getName().equals("E0WingProbe"), "Unexpected fixture player");
            check(player == null, "Only one baseline fixture actor is admitted");
            player = joined; server = joined.server;
            report.addProperty("uuid", joined.getUUID().toString());
            report.addProperty("memoryConnection", joined.connection.getConnection().isMemoryConnection());
            var packs = server.getPackRepository().getSelectedIds();
            check(packs.contains("skyweave_compat/parachutist-equipment") == wingsuitPolicy
                    && packs.contains("skyweave_compat/parachutist-red-bull-removal") == drinkRemoval, "Native flight data admission differs");
            var packIds = new JsonArray(); packs.forEach(packIds::add); report.add("nativeServerDataPacks", packIds);
            phase = "waiting-spawn-grace"; record("login"); write();
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() != player) return;
            record("logout"); report.addProperty("nativeLogoutObserved", true);
            if (!finished) {
                finished = true; phase = "interrupted"; report.addProperty("passed", false);
                report.addProperty("error", "Native client disconnected before the fixture completed");
            }
            write();
        });
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Pre event) -> {
            if (event.getEntity() == player && !finished) record("player-tick-pre");
        });
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> {
            if (event.getEntity() == player && !finished) { lastPhysicsTick = server.getTickCount(); record("player-tick-post"); }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, (LivingFallEvent event) -> {
            if (event.getEntity() != player || finished) return;
            fallEvents++;
            var row = record("fall-event"); row.addProperty("distance", event.getDistance());
            row.addProperty("cancelled", event.isCanceled());

        });
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Post event) -> {
            if (event.getEntity() != player || finished) return;
            var row = record("damage-post"); row.addProperty("damage", event.getNewDamage());
            row.addProperty("damageType", event.getSource().getMsgId());
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            if (server != event.getServer()) return;
            record("server-stopping"); report.addProperty("nativeServerStopping", true); write(); active = null;
        });
    }

    private void tick(MinecraftServer value) {
        if (player == null || server != value) return;
        if(finished){if(tracking && !player.hasDisconnected() && trackingViewer!=null && !trackingViewer.hasDisconnected() && value.getTickCount()%5==0)trackingViewer.connection.teleport(player.getX(),player.getY()+1,player.getZ()-6,0,15);return;}
        try {
            if(tracking){
                if(trackingViewer!=null && !trackingViewer.hasDisconnected() && value.getTickCount()%5==0)
                    trackingViewer.connection.teleport(player.getX(),player.getY()+1,player.getZ()-6,0,15);
                check(trackingViewer!=null && !trackingViewer.hasDisconnected() && trackingViewer.isSpectator()
                        && !player.connection.getConnection().isMemoryConnection(),"Native TCP tracking viewer/primary missing");
            }
            check(value.getPlayerCount() == (tracking?2:1) && player.serverLevel() == value.overworld(), "Fixture actor/level changed");
            check(++worldTicks <= 1600, "Session tick bound exceeded");
            if (phase.equals("waiting-spawn-grace") && spawnGrace() <= 0) {
                phase = "ready"; record("native-spawn-grace-ended");
            }
            Path command = root.resolve("wingsuit-command.json");
            if (Files.isRegularFile(command)) {
                check(Files.size(command) < 2048, "Session command bound exceeded");
                var request = JsonParser.parseString(Files.readString(command)).getAsJsonObject();
                if (request.get("sequence").getAsInt() > sequence) {
                    check(request.get("sequence").getAsInt() == sequence + 1, "Nonsequential session request");
                    sequence++;
                    if (request.get("operation").getAsString().equals("start")) begin(request.get("case").getAsString());
                    else {
                        check(request.get("operation").getAsString().equals("finish") && cases.size() == modeNames.size() && phase.equals("landed"), "Unexpected session finish");
                        finished = true; phase = "complete"; report.addProperty("passed", true);
                        write(); return;
                    }
                }
            }
            if (phase.equals("airborne")) {
                check(ItemStack.matches(expectedChest, player.getItemBySlot(EquipmentSlot.CHEST)) && ItemStack.matches(expectedBack, CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("back").orElseThrow().getStacks().getStackInSlot(0)), "Back/Chest equipment changed during native flight");
                boolean flying = WingsuitState.flying(player);
                flew |= flying;
                if (grappleWing != null) grappleWing.tick(player, flying);
                if (climbing) {
                    if (player.onClimbable()) {
                        climbTicks++;
                        if (flying) flyingClimbTicks++;
                    }
                    int age = server.getTickCount() - startedAt;
                    check(age < 240, "Climbing observation deadline exceeded");
                    if (age >= (mode.equals("ladder-jump") ? 60 : 120)) {
                        check(climbTicks >= 10, "Actual ladder contact was not observed long enough");
                        if (mode.equals("flight-into-ladder")) check(flew && starts > 0, "Original airborne native start was not observed");
                        if (expectClimbingRetirement) check(flyingClimbTicks == 0 && WingsuitState.equipped(player).getDamageValue() == 0,
                                "Connected ladder retained wingsuit flight or wear");
                        current.addProperty("climbTicks", climbTicks);
                        current.addProperty("flyingClimbTicks", flyingClimbTicks);
                        current.addProperty("flew", flew); current.addProperty("startCommands", starts);
                        current.addProperty("suitDamage", WingsuitState.equipped(player).getDamageValue());
                        current.addProperty("movementPackets", movements);
                        cases.add(current); phase = "landed"; record("climbing-observation-complete");
                    }
                    write(); return;
                }
                if (mode.equals("corrected-after-flight") && flying && player.getFallFlyingTicks() >= 5 && !corrected) {
                    var before = record("fixture-midflight-correction-request");
                    if (protection) check(before.get("episodePresent").getAsBoolean() && before.get("episode_motion").getAsBoolean(), "Correction negative requires an actually qualified episode");
                    requestingCorrection = true;
                    try { player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()); }
                    finally { requestingCorrection = false; }
                    corrected = true; var after = record("fixture-midflight-correction-return");
                    if (protection) check(!after.get("episodePresent").getAsBoolean(), "Original correction did not retire episode");
                }
                if (flightLifetime && mode.endsWith("after-flight") && !mode.equals("exhausted-after-flight")
                        && flying && player.getFallFlyingTicks() >= 5 && !lifetimeTransition) {
                    var before = record("fixture-lifetime-request");
                    if (protection) check(before.get("episodePresent").getAsBoolean() && before.get("episode_motion").getAsBoolean(), "Lifetime control requires native qualified flight motion");
                    if (mode.equals("native-stop-after-flight")) player.stopFallFlying();
                    else {
                        var body = CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("body").orElseThrow().getStacks();
                        retainedSuit = WingsuitState.equipped(player).copy();
                        check(player.getOffhandItem().isEmpty(), "Lifetime source custody slot is occupied");
                        var extracted = body.extractItem(0, 1, false);
                        check(ItemStack.matches(retainedSuit, extracted) && WingsuitState.equipped(player).isEmpty(), "Original native extraction did not preserve the equipped suit");
                        player.setItemSlot(EquipmentSlot.OFFHAND, extracted);
                        if (mode.equals("replaced-after-flight")) {
                            check(body.insertItem(0, retainedSuit.copy(), false).isEmpty(), "Native replacement suit admission failed");
                            check(ItemStack.matches(retainedSuit, WingsuitState.equipped(player)), "Replacement source components differ before native wear");
                        }
                    }
                    lifetimeTransition = true;
                    current.add("equipmentAtTransition", equipment(player)); record("fixture-lifetime-return");
                }
                if (retainedSuit != null) check(ItemStack.matches(retainedSuit, player.getOffhandItem()), "Extracted native source was changed or lost");
                if (mode.equals("exhausted-after-flight") && flying && player.getFallFlyingTicks() >= 3 && !exhausted) {
                    var suit = WingsuitState.equipped(player);
                    suit.setDamageValue(suit.getMaxDamage() - 2);
                    exhausted = true; record("arrange-native-wear-exhaustion");
                }
                check(server.getTickCount() - startedAt < 400, "Native landing deadline exceeded");
                if (fallEvents > 0 && player.onGround()) {
                    boolean expectedProtection = protection && (mode.equals("severe-flight") || mode.equals("exhausted-after-flight") || mode.equals("native-stop-after-flight") || mode.equals("wing-grapple-detach") || mode.equals("early-packet-flight") && correctionsAfterStart == 0);
                    if (!mode.equals("corrected-after-flight") && !mode.equals("early-packet-flight")) check(correctionsAfterStart == 0, "Positive flight admission invalidated by native correction");
                    if (mode.equals("post-flight-walkoff")) check(nativeCorrections == 0, "Ordinary expiry control was independently corrected");
                    if (mode.equals("corrected-after-flight")) check(corrected, "Explicit native correction was not exercised");
                    if (flightLifetime && mode.endsWith("after-flight") && !mode.equals("exhausted-after-flight")) check(lifetimeTransition, "Native lifetime transition was not exercised");
                    current.addProperty("nativeCorrections", nativeCorrections); current.addProperty("correctionsAfterStart", correctionsAfterStart);
                    check(fallEvents == 1 && fallResults == 1 && cancelledFalls == (expectedProtection ? 1 : 0), "Native fall cancellation missing/duplicated");
                    if (grappleWing == null) check(expectedProtection ? player.getHealth() == 100 : player.getHealth() < 100,
                            "Native connected landing health differs from selected policy");
                    else { grappleWing.landed(player, trace, expectedProtection); current.add("grapple",grappleWing.snapshot(player)); }
                    check((mode.equals("never-flew") || mode.equals("post-flight-walkoff")) ? !flew && starts == 0 : flew && starts > 0, "Native start/flight observation differs");
                    if (mode.equals("exhausted-after-flight")) {
                        var suit = WingsuitState.equipped(player);
                        check(exhausted && !suit.isEmpty() && suit.getDamageValue() == suit.getMaxDamage() - 1,
                                "Native timed exhaustion not observed");
                    }
                    if (mode.equals("post-flight-walkoff")) check(previousSource == WingsuitState.equipped(player)
                            && current.getAsJsonObject("equipmentBefore").get("body").equals(equipment(player).get("body")), "Post-flight ordinary fall changed source or wear");
                    current.add("equipmentAfter", equipment(player));
                    current.addProperty("healthAfter", player.getHealth()); current.addProperty("flew", flew);
                    current.addProperty("startCommands", starts); current.addProperty("movementPackets", movements);
                    current.addProperty("finalFallResults", fallResults);
                    current.addProperty("cancelledFalls", cancelledFalls);
                    current.addProperty("fallEvents", fallEvents); current.addProperty("suitDamage", WingsuitState.equipped(player).getDamageValue());
                    cases.add(current); phase = "landed"; record("landed");
                }
            }
            write();
        } catch (Throwable failure) {
            failure.printStackTrace(); finished = true; phase = "failed";
            if (current != null) {
                current.addProperty("observedFallEvents", fallEvents); current.addProperty("observedFallResults", fallResults);
                current.addProperty("observedCancelledFalls", cancelledFalls); current.add("equipmentAtFailure", equipment(player));
                report.add("failedCase", current.deepCopy());
            }
            report.addProperty("error", failure.toString()); report.addProperty("passed", false); write();
        }
    }

    private void begin(String name) {
        check(phase.equals("ready") || phase.equals("landed"), "Previous case is still active");
        check(modeNames.get(cases.size()).equals(name), "Unexpected case order");
        mode = name; current = new JsonObject(); current.addProperty("case", name);
        check(spawnGrace() <= 0, "Original spawn protection still active");
        current.addProperty("spawnGraceAtSetup", spawnGrace());
        starts = movements = fallEvents = cancelledFalls = fallResults = 0; flew = exhausted = false;
        climbTicks = flyingClimbTicks = nativeCorrections = correctionsAfterStart = 0; corrected = false;
        lifetimeTransition = false; retainedSuit = null;
        if (flightLifetime && !player.getOffhandItem().isEmpty()) {
            var previous = player.getOffhandItem().copy();
            check(player.getInventory().add(previous) && previous.isEmpty(), "Owned fixture cannot retain the previous extracted suit");
            player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        }
        player.setGameMode(GameType.SURVIVAL);
        player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100); player.setHealth(100);
        if (name.equals("post-flight-walkoff")) {
            check(player.onGround() && !player.isFallFlying() && player.fallDistance == 0 && previousSource == WingsuitState.equipped(player), "Post-landing source/contact was not retained");
            current.addProperty("retainedPreviousSource", true); current.addProperty("noTeleportOrEquipmentSetup", true);
            current.add("equipmentBefore", equipment(player));
            startedAt = server.getTickCount(); phase = "airborne"; record("grounded-walkoff-arranged"); return;
        }
        player.stopFallFlying(); player.fallDistance = 0;
        var armor = new ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE); armor.setDamageValue(17);
        player.setItemSlot(EquipmentSlot.CHEST, armor); expectedChest = armor.copy();
        var back = CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("back").orElseThrow().getStacks();
        back.extractItem(0, 1, false);
        var backpack = BuiltInRegistries.ITEM.get(ResourceLocation.parse("travelersbackpack:standard")).getDefaultInstance();
        check(!backpack.isEmpty() && back.insertItem(0, backpack, false).isEmpty(), "Native Back backpack admission failed"); expectedBack = backpack.copy();
        var body = CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("body").orElseThrow().getStacks();
        body.extractItem(0, 1, false);
        var suit = BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:wingsuit")).getDefaultInstance();
        check(body.insertItem(0, suit, false).isEmpty(), "Native Body suit admission failed");
        check(WingsuitState.equipped(player) == body.getStackInSlot(0), "Native Body source missing");
        previousSource = body.getStackInSlot(0);
        if(grappleWing!=null)grappleWing.arrange(player);
        current.add("equipmentBefore", equipment(player));
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++)
            player.serverLevel().setBlock(new BlockPos(x, 100, z), Blocks.STONE.defaultBlockState(), 3);
        if (!climbing) for (int x = -4; x <= 4; x++) for (int z = 5; z <= 16; z++)
            player.serverLevel().setBlock(new BlockPos(x, 70, z), Blocks.STONE.defaultBlockState(), 3);
        if (climbing) for (int y = 101; y <= 200; y++) {
            player.serverLevel().setBlock(new BlockPos(0, y, -1), Blocks.STONE.defaultBlockState(), 3);
            player.serverLevel().setBlock(new BlockPos(0, y, 0), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH), 3);
        }
        player.setDeltaMovement(Vec3.ZERO);
        arrangingCorrection = true;
        try { player.connection.teleport(.5, climbing ? (name.equals("ladder-jump") ? 140 : 210) : 160, .5, grappleWing==null ? 0 : 180, grappleWing==null ? 90 : -15); }
        finally { arrangingCorrection = false; }
        player.setOnGround(false); startedAt = server.getTickCount(); phase = "airborne"; record("case-arranged");
    }

    private JsonObject equipment(net.minecraft.world.entity.player.Player actor) {
        var out = new JsonObject(); var inv = CuriosApi.getCuriosInventory(actor).orElseThrow();
        for (String name : java.util.List.of("body", "back")) out.add(name, ItemStack.OPTIONAL_CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, actor.registryAccess()), inv.getStacksHandler(name).orElseThrow().getStacks().getStackInSlot(0)).getOrThrow());
        out.add("chest", ItemStack.OPTIONAL_CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, actor.registryAccess()), actor.getItemBySlot(EquipmentSlot.CHEST)).getOrThrow());
        if (flightLifetime) {
            out.add("offhand", ItemStack.OPTIONAL_CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, actor.registryAccess()), actor.getOffhandItem()).getOrThrow());
            var inventory = new JsonArray();
            for (var stack : actor.getInventory().items) inventory.add(ItemStack.OPTIONAL_CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, actor.registryAccess()), stack).getOrThrow());
            out.add("inventory", inventory);
        }
        if(grappleWing!=null)out.add("mainhand",ItemStack.OPTIONAL_CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,actor.registryAccess()),actor.getMainHandItem()).getOrThrow());
        return out;
    }

    private JsonObject record(String operation) {
        check(trace.size() < 12000, "Native journal bound exceeded");
        var row = new JsonObject(); row.addProperty("operation", operation); row.addProperty("case", mode);
        row.addProperty("serverTick", server == null ? -1 : server.getTickCount());
        if (player != null) {
            var suit = WingsuitState.equipped(player);
            check(sources.size() < 128, "Native source identity bound exceeded");
            int identity = suit.isEmpty() ? 0 : sources.computeIfAbsent(suit, ignored -> ++sourceCounter);
            row.addProperty("source", identity); row.addProperty("suitDamage", suit.getDamageValue());
            row.addProperty("wingFlying", WingsuitState.flying(player)); row.addProperty("fallFlying", player.isFallFlying());
            row.addProperty("onGround", player.onGround()); row.addProperty("y", player.getY());
            row.addProperty("x", player.getX()); row.addProperty("z", player.getZ());
            row.addProperty("yaw",player.getYRot());row.addProperty("pitch",player.getXRot());
            row.addProperty("fallDistance", player.fallDistance); row.addProperty("health", player.getHealth());
            row.addProperty("fallFlyingTicks", player.getFallFlyingTicks());
            row.addProperty("spawnGrace", spawnGrace());
            row.addProperty("verticalCollision", player.verticalCollision);
            row.addProperty("verticalCollisionBelow", player.verticalCollisionBelow);
            row.addProperty("horizontalCollision", player.horizontalCollision);
            row.addProperty("velocityY", player.getDeltaMovement().y);
            row.addProperty("onClimbable", player.onClimbable()); row.addProperty("passenger", player.isPassenger());
            row.addProperty("nativeSupport", player.mainSupportingBlockPos.isPresent());
            row.addProperty("supportPosition", player.mainSupportingBlockPos.map(BlockPos::toShortString).orElse(""));
            row.addProperty("episodeTrackingAvailable", false);
            row.addProperty("episodePresent", false);
        }
        if (player != null) try {
            var type = net.minecraft.server.network.ServerGamePacketListenerImpl.class;
            for (String name : java.util.List.of("firstGoodY", "lastGoodY", "awaitingPositionFromClient")) {
                var field = type.getDeclaredField(name); field.setAccessible(true); var value = field.get(player.connection);
                if (value instanceof Double number) row.addProperty("native_" + name, number);
                else row.addProperty("nativeAwaitingTeleport", value != null);
            }
        } catch (ReflectiveOperationException failure) { throw new IllegalStateException("Exact native movement-baseline diagnostic unavailable", failure); }
        if(player!=null && grappleWing!=null)row.add("grapple",grappleWing.snapshot(player));
        trace.add(row); return row;
    }

    public static void fallResult(net.minecraft.world.entity.LivingEntity actor, float distance, float multiplier, float[] result) {
        var self = active;
        if (self == null || actor != self.player || !self.player.server.isSameThread() || self.finished) return;
        self.fallResults++;
        if (result == null) self.cancelledFalls++;
        var row = self.record("fall-result");
        row.addProperty("originalDistance", distance); row.addProperty("originalMultiplier", multiplier);
        row.addProperty("finalCancelled", result == null);
        if (result != null) {
            row.addProperty("returnedDistance", result[0]); row.addProperty("returnedMultiplier", result[1]);
        }
    }

    public static void movement(ServerPlayer actor, ServerboundMovePlayerPacket packet, boolean after) {
        var self = active;
        if (self == null || actor != self.player || !actor.server.isSameThread() || self.finished) return;
        if (!after) self.movements++;
        var row = self.record(after ? "move-packet-return" : "move-packet-head");
        row.addProperty("packetClass", packet.getClass().getSimpleName()); row.addProperty("packetHasPosition", packet.hasPosition()); row.addProperty("packetOnGround", packet.isOnGround()); row.addProperty("packetY", packet.getY(actor.getY()));
    }

    public static void command(ServerPlayer actor, ServerboundPlayerCommandPacket packet, boolean after) {
        var self = active;
        if (self == null || actor != self.player || !actor.server.isSameThread() || self.finished) return;
        if (!after && packet.getAction() == ServerboundPlayerCommandPacket.Action.START_FALL_FLYING) self.starts++;
        var row = self.record(after ? "command-packet-return" : "command-packet-head");
        row.addProperty("action", packet.getAction().name());
    }

    public static void correction(ServerPlayer actor, double x, double y, double z) {
        var self = active;
        if (self == null || actor != self.player || !actor.server.isSameThread() || self.finished) return;
        if (!self.arrangingCorrection && self.phase.equals("airborne")) { self.nativeCorrections++; if (self.starts > 0) self.correctionsAfterStart++; }
        var row = self.record("native-correction"); row.addProperty("fixtureArrangement", self.arrangingCorrection); row.addProperty("fixtureRequested", self.requestingCorrection);
        row.addProperty("targetX", x); row.addProperty("targetY", y); row.addProperty("targetZ", z);
        var callers = new JsonArray();
        java.util.Arrays.stream(Thread.currentThread().getStackTrace()).skip(2).limit(10)
                .forEach(frame -> callers.add(frame.getClassName() + "." + frame.getMethodName())); row.add("nativeCallers", callers);
    }

    public static void correctionReturned(ServerPlayer actor) {
        var self = active;
        if (self == null || actor != self.player || !actor.server.isSameThread() || self.finished) return;
        self.record("native-correction-return");
    }

    public static void grappleKey(ServerPlayer actor,ItemStack stack,String key,boolean down,boolean after) {
        var self=active;if(self==null || actor!=self.player || self.finished || self.grappleWing==null || !actor.server.isSameThread())return;
        self.grappleWing.key(key,down,after);var row=self.record(after?"native-hook-key-return":"native-hook-key-head");row.addProperty("key",key);row.addProperty("down",down);row.addProperty("currentStackReference",stack==actor.getMainHandItem());
    }

    private void write() {
        try {
            var state = new JsonObject(); state.addProperty("phase", phase); state.addProperty("case", mode);
            if(tracking && player!=null){state.addProperty("trackingSubjectUuid",player.getUUID().toString());state.addProperty("trackingSubjectEntityId",player.getId());state.addProperty("trackingSubjectOnGround",player.onGround());state.addProperty("trackingActualPlayers",server.getPlayerCount());}
            state.addProperty("sequence", sequence); state.addProperty("completedCases", cases.size());
            if (player != null) { state.addProperty("nativeStartReady", nativeStartReady()); state.add("equipment", equipment(player)); state.addProperty("y", player.getY()); state.addProperty("wingFlying", WingsuitState.flying(player)); state.addProperty("health", player.getHealth()); state.addProperty("suitDamage", WingsuitState.equipped(player).getDamageValue()); state.addProperty("onClimbable", player.onClimbable()); }
            if(player!=null && grappleWing!=null)state.add("grapple",grappleWing.snapshot(player));
            if (report.has("error")) state.add("error", report.get("error"));
            if (finished || phase.equals("landed")) atomic(root.resolve("wingsuit-server-trace.json"), report);
            atomic(root.resolve("wingsuit-server-state.json"), state);
        } catch (Exception e) { throw new IllegalStateException("Cannot retain session evidence", e); }
    }
    private boolean nativeStartReady() {
        if (lastPhysicsTick <= startedAt || player.onGround() || player.mainSupportingBlockPos.isPresent()) return false;
        try {
            var type = net.minecraft.server.network.ServerGamePacketListenerImpl.class;
            var awaiting = type.getDeclaredField("awaitingPositionFromClient"); awaiting.setAccessible(true);
            var firstY = type.getDeclaredField("firstGoodY"); firstY.setAccessible(true);
            return awaiting.get(player.connection) == null && Math.abs(firstY.getDouble(player.connection) - player.getY()) < 1;
        } catch (ReflectiveOperationException failure) { throw new IllegalStateException("Exact native teleport/baseline admission unavailable", failure); }
    }
    private int spawnGrace() {
        try {
            var field = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            field.setAccessible(true); return field.getInt(player);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException("Cannot observe native spawn grace", e); }
    }
    private static void atomic(Path target, JsonObject value) throws java.io.IOException {
        Path temporary = target.resolveSibling(target.getFileName() + ".pending");
        Files.writeString(temporary, value.toString()); Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
