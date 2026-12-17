package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.tazer.clutternomore.network.ChangeShape;
import dev.tazer.clutternomore.network.ClutterNoMoreNetwork;
import dev.tazer.clutternomore.shape.ShapeMap;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Supplier;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Reuses the task-owned world; native local-channel packet checks, not physical gestures. */
final class ClientConstructionPacketProbe {
    private static final String WORLD = System.getProperty("neighbors.probe.constructionWorld", "construction-review");
    private final boolean prisonBench = WORLD.equals("prison-foundation");
    private PrisonFoundationJourney prison;
    private final boolean commonBench = WORLD.equals("animation-packet-flat");
    private JsonObject commonOwnership, initialRoster;
    private net.minecraft.nbt.ListTag borrowedInventory;
    private net.minecraft.nbt.CompoundTag borrowedFood;
    private net.minecraft.world.phys.Vec3 borrowedPosition, borrowedVelocity;
    private GameType borrowedMode;
    private float borrowedYaw, borrowedPitch, borrowedHealth, borrowedFall;
    private int borrowedSelected;
    private boolean borrowedFlying, borrowedGui;
    private net.minecraft.client.CameraType borrowedCamera;
    private final Minecraft mc = Minecraft.getInstance();
    private final JsonObject request;
    private final JsonArray planned;
    private final JsonArray rows = new JsonArray();
    private final Path output;
    private JsonObject current;
    private JsonObject initializedFrom, recoveredSurface;
    private boolean opened, initialized, blocked, done;
    private boolean startupRespawnRequested;
    private int startupWaited;
    private int index, step, waited, frames;
    private boolean surfaceCapture;
    private long handledBefore;
    private ItemStack specimen;
    private ConstructionChiselJourney chisel;
    private ConstructionFurnitureJourney furniture;
    private ConstructionPowerJourney power;
    private ConstructionKilnJourney kiln;
    private ConstructionKilnAutomation kilnAutomation;
    private ConstructionShaderJourney shader;
    private ConstructionMovingJourney moving;
    private ConstructionSavedJourney saved;
    private ConstructionCreateJourney create;
    private ConstructionCollisionJourney collision;
    private ConstructionReplayJourney replay;
    private ConstructionEmiJourney emi;

    ClientConstructionPacketProbe() {
        try {
            Path root = mc.gameDirectory.toPath().toRealPath();
            Path source = Path.of(System.getenv("SKYWEAVE_PACKET_REQUEST")).toAbsolutePath().normalize();
            request = AnimationPacketIO.read(root, source.toString());
            if (!WORLD.equals("construction-review") && !commonBench && !prisonBench) throw new IllegalArgumentException("Unsupported owned construction world");
            output = Path.of(request.get("sessionDirectory").getAsString()).toRealPath();
            var marker = com.google.gson.JsonParser.parseString(Files.readString(root.resolve("building-authoring-fixture.json"))).getAsJsonObject();
            if (!"construction7".equals(marker.get("owner").getAsString()) || !output.startsWith(root.resolve("packet-sessions"))
                    || !source.getParent().equals(output) || Files.exists(output.resolve("native-result.json"))
                    || !prisonBench && !Files.isRegularFile(root.resolve(commonBench ? "copycat-common-world.json" : "saves/" + WORLD + "/.construction7-world.json")))
                throw new IllegalArgumentException("Exact owned construction bench/world and fresh packet session required");
            planned = request.getAsJsonObject("plan").getAsJsonArray("cases");
            if (prisonBench) prison = new PrisonFoundationJourney(mc, request, root, output, this::requireDesktopAccess);
            if (commonBench) {
                Path ownership = root.resolve("copycat-common-world.json");
                if (Files.isSymbolicLink(ownership) || Files.size(ownership) > 4096) throw new IllegalArgumentException("Invalid common-world declaration");
                commonOwnership = com.google.gson.JsonParser.parseString(Files.readString(ownership)).getAsJsonObject();
                if (!commonOwnership.get("owner").getAsString().equals("skyweave-copycat-review")
                        || !commonOwnership.get("world").getAsString().equals(WORLD)) throw new IllegalArgumentException("Common-world owner mismatch");
                for (var raw : planned) if (!ConstructionSurfaceProbe.familyCase(raw.getAsJsonObject().get("id").getAsString())
                        && !java.util.Set.of("create_bearing_linear","shader_pack_transition").contains(raw.getAsJsonObject().get("id").getAsString()))
                    throw new IllegalArgumentException("Common-world reuse admits only selected surface-family fixtures");
            }
        } catch (Exception failure) { throw new IllegalStateException("Client construction packet admission", failure); }
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) -> {
            if (done) return;
            try { requireDesktopAccess(); }
            catch (Throwable failure) { fail(failure); return; }
            if (prisonBench && prison != null) try { prison.renderFrame(); } catch (Throwable failure) { fail(failure); }
            if (replay != null) try { replay.renderFrame(); } catch (Throwable failure) { fail(failure); }
            if (emi != null) try { emi.renderFrame(); } catch (Throwable failure) { fail(failure); }
            if (collision != null && collision.needsCapture() && mc.screen == null && mc.getOverlay() == null && mc.isWindowActive()) {
                try {
                    collision.prepareCaptureCamera();
                    if (++frames >= 6 && ConstructionSurfaceProbe.capture(mc, output.resolve("cases").resolve(String.format("%04d", index)).resolve("collision/frame.jpg"))) {
                        collision.captured(); current.addProperty("collisionCapture", "cases/" + String.format("%04d", index) + "/collision/frame.jpg");
                    }
                } catch (Throwable failure) { fail(failure); }
            }
            if (create != null && create.needsCapture() && mc.screen == null && mc.getOverlay() == null && mc.isWindowActive()) {
                try {
                    create.prepareCaptureCamera();
                    if (++frames >= 6 && ConstructionSurfaceProbe.capture(mc, output.resolve("cases").resolve(String.format("%04d", index)).resolve("create/frame.jpg"))) {
                        create.captured(); current.addProperty("createCapture", "cases/" + String.format("%04d", index) + "/create/frame.jpg");
                    }
                } catch (Throwable failure) { fail(failure); }
            }
            if (moving != null && moving.needsCapture() && mc.screen == null && mc.getOverlay() == null && mc.isWindowActive()) {
                try {
                    moving.prepareCaptureCamera();
                    String name = moving.captureName();
                    if (++frames >= 6 && ConstructionSurfaceProbe.capture(mc, output.resolve("cases").resolve(String.format("%04d", index)).resolve(name).resolve("frame.jpg"))) {
                        moving.captured(); current.addProperty(name + "Capture", "cases/" + String.format("%04d", index) + "/" + name + "/frame.jpg");
                    }
                } catch (Throwable failure) { fail(failure); }
            }
            if (!done && chisel != null && chisel.needsCapture() && mc.screen != null && mc.getOverlay() == null && mc.isWindowActive()) {
                try {
                    if (++frames >= 6 && ConstructionSurfaceProbe.capture(mc, output.resolve("cases").resolve(String.format("%04d", index)).resolve("menu.jpg"))) {
                        chisel.captured(); current.addProperty("menuCapture", "cases/" + String.format("%04d", index) + "/menu.jpg");
                    }
                } catch (Throwable failure) { fail(failure); }
            }
            if (!done && power != null && power.needsCapture() && mc.screen != null && mc.getOverlay() == null && mc.isWindowActive()) {
                try {
                    if (++frames >= 6 && ConstructionSurfaceProbe.capture(mc, output.resolve("cases").resolve(String.format("%04d", index)).resolve("workbench.jpg"))) {
                        power.captured(); current.addProperty("workbenchCapture", "cases/" + String.format("%04d", index) + "/workbench.jpg");
                    }
                } catch (Throwable failure) { fail(failure); }
            }
            if (!done && kiln != null && kiln.needsCapture() && mc.screen != null && mc.getOverlay() == null && mc.isWindowActive()) {
                try {
                    if (++frames >= 6 && ConstructionSurfaceProbe.capture(mc, output.resolve("cases").resolve(String.format("%04d", index)).resolve("kiln.jpg"))) {
                        kiln.captured(); current.addProperty("kilnCapture", "cases/" + String.format("%04d", index) + "/kiln.jpg");
                    }
                } catch (Throwable failure) { fail(failure); }
            }
            if (!done && furniture != null && furniture.needsCapture() && mc.getOverlay() == null && mc.isWindowActive()) {
                try {
                    if (++frames >= 6 && ConstructionSurfaceProbe.capture(mc, output.resolve("cases").resolve(String.format("%04d", index)).resolve("furniture.jpg"))) {
                        furniture.captured(); current.addProperty("furnitureCapture", "cases/" + String.format("%04d", index) + "/furniture.jpg");
                    }
                } catch (Throwable failure) { fail(failure); }
            }
            if (!done && !surfaceCapture && step == 22 && mc.screen == null && mc.getOverlay() == null && mc.isWindowActive()) {
                try {
                    var effects = ConstructionSurfaceProbe.effects(mc); current.add("surfaceFrameEffects", effects);
                    if (!ConstructionSurfaceProbe.effectsQuiet(effects)) { frames = 0; return; }
                    if (++frames >= 6 && ConstructionSurfaceProbe.capture(mc, output.resolve("cases").resolve(String.format("%04d", index)).resolve("surface.jpg")))
                        surfaceCapture = true;
                } catch (Throwable failure) { fail(failure); }
            }
        });
        status("admitted");
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
    }

    private <T> T server(Supplier<T> action) throws Exception {
        requireDesktopAccess();
        return mc.getSingleplayerServer().submit(() -> {
            try { requireDesktopAccess(); }
            catch (Exception failure) { throw new IllegalStateException("Desktop access ended before server action", failure); }
            return action.get();
        }).get(10, TimeUnit.SECONDS);
    }

    private ServerPlayer actor() {
        var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
        if (player == null) throw new IllegalStateException("Owned review actor is not joined");
        return player;
    }

    private void tick() {
        if (done || mc.getOverlay() != null) return;
        try {
            requireDesktopAccess();
            if (replay != null) {
                var checks = replay.tick(current);
                if (checks != null) { replay = null; finishObservation(checks); }
                return;
            }
            if (!opened) {
                if (!(mc.screen instanceof TitleScreen)) return;
                opened = true;
                if (commonBench) initialRoster = CopycatCoverageRoster.capture();
                if (prisonBench) { prison.openWorld(); return; }
                mc.createWorldOpenFlows().openWorld(WORLD, () -> fail(new IllegalStateException("Owned saved world did not open")));
                return;
            }
            if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) return;
            if (!mc.isWindowActive()) throw new IllegalStateException("Construction review interrupted by window focus loss");
            if (!initialized && prisonBench) {
                if (mc.screen != null) return;
                if (!prison.initialize()) return; initializedFrom = snapshot(); initialized = true; step = 0; waited = 0; return;
            }
            if (!initialized) {
                if (++startupWaited % 40 == 0) status("startup-wait");
                if (startupWaited > 240) throw new IllegalStateException("Owned actor did not become ready: screen="
                        + (mc.screen == null ? "none" : mc.screen.getClass().getName()) + ",health=" + mc.player.getHealth());
                if (mc.screen instanceof net.minecraft.client.gui.screens.DeathScreen) {
                    recoverStartupDeath50(); return;
                }
                if (mc.screen != null) return;
                if (!mc.player.isAlive() || !server(() -> actor().isAlive())) throw new IllegalStateException("Owned actor is not living before fixture setup");
                if (startupRespawnRequested) recoveredSurface.add("afterNativeRespawn", snapshot());
                if (commonBench) {
                    if (!mc.player.getUUID().toString().equals(commonOwnership.get("actorUuid").getAsString())) throw new IllegalStateException("Common-world actor differs from the admitted identity");
                    if (request.getAsJsonObject("plan").has("recoverSurface187")) {
                        Path proof = mc.gameDirectory.toPath().resolve("packet-sessions/0187/native-result.json");
                        String expected = request.getAsJsonObject("plan").get("recoverSurface187").getAsString();
                        String digest = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(proof)));
                        if (!expected.equals(digest)) throw new IllegalStateException("Interrupted187 proof differs; no recovery");
                        var previous = com.google.gson.JsonParser.parseString(Files.readString(proof)).getAsJsonObject();
                        if (!previous.get("commonActorRestored").getAsBoolean() || !previous.get("error").getAsString().equals("java.lang.IllegalStateException: Expected the marked isolated resource world"))
                            throw new IllegalStateException("Unexpected interrupted187 disposition");
                        recoveredSurface = ConstructionSurfaceProbe.recoverCommonPanel187(mc);
                    }
                    if (request.getAsJsonObject("plan").has("recoverSurface189")) {
                        Path proof=mc.gameDirectory.toPath().resolve("packet-sessions/0189/native-result.json");
                        String digest=java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(proof)));
                        if (!digest.equals(request.getAsJsonObject("plan").get("recoverSurface189").getAsString()))throw new IllegalStateException("Interrupted189 proof differs");
                        var previous=com.google.gson.JsonParser.parseString(Files.readString(proof)).getAsJsonObject();
                        if (!previous.get("commonActorRestored").getAsBoolean() || !previous.get("error").getAsString().contains("Unsupported/bounded native static quad submission"))throw new IllegalStateException("Unexpected interrupted189 state");
                        recoveredSurface=ConstructionSurfaceProbe.recoverCommonPipe189(mc);
                    }
                    if (request.getAsJsonObject("plan").has("recoverSurface190")) {
                        Path proof=mc.gameDirectory.toPath().resolve("packet-sessions/0190/native-result.json");
                        String digest=java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(proof)));
                        if(!digest.equals(request.getAsJsonObject("plan").get("recoverSurface190").getAsString()))throw new IllegalStateException("Interrupted190 proof differs");
                        var previous=com.google.gson.JsonParser.parseString(Files.readString(proof)).getAsJsonObject();
                        if(!previous.get("commonActorRestored").getAsBoolean() || !previous.getAsJsonArray("cases").get(2).getAsJsonObject().get("id").getAsString().equals("surface_family_linear_glass"))throw new IllegalStateException("Unexpected interrupted190 surface");
                        recoveredSurface=ConstructionSurfaceProbe.recoverCommonLinear190(mc);
                    }
                    borrowCommonActor();
                } else if (!"Construction7".equals(mc.getUser().getName())) throw new IllegalStateException("Expected the explicit owned review identity");
                initializedFrom = snapshot();
                boolean initialize = request.getAsJsonObject("plan").has("initializeFixture")
                        && request.getAsJsonObject("plan").get("initializeFixture").getAsBoolean();
                boolean recover = request.getAsJsonObject("plan").has("recoverInterruptedDoor")
                        && request.getAsJsonObject("plan").get("recoverInterruptedDoor").getAsBoolean();
                boolean recoverEffortless = request.getAsJsonObject("plan").has("recoverInterruptedEffortlessSetup");
                boolean recoverPower = request.getAsJsonObject("plan").has("recoverPowerAfter44");
                boolean recoverWood = request.getAsJsonObject("plan").has("recoverWoodBeforePlacement46");
                boolean recoverFamily56 = request.getAsJsonObject("plan").has("recoverInternalBars56");
                boolean recoverMigration57 = request.getAsJsonObject("plan").has("recoverMigratedSlab57");
                boolean recoverMoving66 = request.getAsJsonObject("plan").has("recoverMoving66");
                boolean recoverMoving67 = request.getAsJsonObject("plan").has("recoverMoving67");
                boolean recoverFixtureDrops72 = request.getAsJsonObject("plan").has("recoverFixtureDrops72");
                if (recoverFixtureDrops72) {
                    var record = request.getAsJsonObject("plan").getAsJsonObject("recoverFixtureDrops72");
                    Path root = mc.gameDirectory.toPath().toRealPath();
                    Path source = root.resolve("construction-fixture-glass72.json");
                    if (!Files.isRegularFile(source, java.nio.file.LinkOption.NOFOLLOW_LINKS) || Files.size(source) > 65536) throw new IllegalStateException("Missing exact fixture72 material accounting");
                    String digest = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source)));
                    if (!digest.equals(record.get("sha256").getAsString())) throw new IllegalStateException("Fixture72 saved accounting changed");
                    var manifest = com.google.gson.JsonParser.parseString(Files.readString(source)).getAsJsonObject();
                    if (manifest.get("worldInode").getAsLong() != 336714202L || !manifest.get("status").getAsString().equals("READ_ONLY_OWNED_FIXTURE_GLASS_ACCOUNTING")) throw new IllegalStateException("Wrong saved fixture72 accounting context");
                    recoveredSurface = ConstructionMovingJourney.recoverFixtureMaterials72(mc, this::requireDesktopAccess, manifest.getAsJsonObject("nativeSavedCounts"));
                    if (!recoveredSurface.get("ready").getAsBoolean()) return;
                    recoveredSurface.addProperty("sourceSha256", digest); server(() -> { resetPlayer(); return null; });
                }
                if (recoverMoving67) {
                    var record = request.getAsJsonObject("plan").getAsJsonObject("recoverMoving67");
                    String relative = record.get("result").getAsString();
                    Path source = mc.gameDirectory.toPath().resolve(relative).normalize().toRealPath();
                    if (!relative.equals("packet-sessions/0067/native-result.json") || !source.startsWith(mc.gameDirectory.toPath().toRealPath())) throw new IllegalStateException("Unexpected moving67 provenance");
                    String digest = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source)));
                    if (!digest.equals(record.get("sha256").getAsString())) throw new IllegalStateException("Moving67 record changed");
                    var failed = com.google.gson.JsonParser.parseString(Files.readString(source)).getAsJsonObject().getAsJsonArray("cases").get(1).getAsJsonObject();
                    var recovered = ConstructionMovingJourney.recoverMixed67(mc, this::requireDesktopAccess, failed);
                    if (recovered == null) return;
                    recoveredSurface = recovered; recoveredSurface.addProperty("sourceSha256", digest);
                    server(() -> { resetPlayer(); return null; });
                }
                if (recoverMoving66) {
                    var record = request.getAsJsonObject("plan").getAsJsonObject("recoverMoving66");
                    String relative = record.get("result").getAsString();
                    Path source = mc.gameDirectory.toPath().resolve(relative).normalize().toRealPath();
                    if (!relative.equals("packet-sessions/0066/native-result.json") || !source.startsWith(mc.gameDirectory.toPath().toRealPath())) throw new IllegalStateException("Unexpected moving66 provenance");
                    String digest = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source)));
                    if (!digest.equals(record.get("sha256").getAsString())) throw new IllegalStateException("Moving66 record changed");
                    var failed = com.google.gson.JsonParser.parseString(Files.readString(source)).getAsJsonObject().getAsJsonArray("cases").get(0).getAsJsonObject();
                    var recovered = ConstructionMovingJourney.recoverPlain66(mc, this::requireDesktopAccess, failed);
                    if (recovered == null) return;
                    recoveredSurface = recovered; recoveredSurface.addProperty("sourceSha256", digest);
                    server(() -> { resetPlayer(); return null; });
                }
                if (recoverMigration57) {
                    var record = request.getAsJsonObject("plan").getAsJsonObject("recoverMigratedSlab57");
                    String relative = record.get("result").getAsString();
                    Path source = mc.gameDirectory.toPath().resolve(relative).normalize().toRealPath();
                    if (!relative.equals("packet-sessions/0057/native-result.json") || !source.startsWith(mc.gameDirectory.toPath().toRealPath())) throw new IllegalStateException("Unexpected migrated-slab fixture provenance");
                    String digest = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source)));
                    if (!digest.equals(record.get("sha256").getAsString())) throw new IllegalStateException("57 migration record changed");
                    recoveredSurface = ConstructionSurfaceProbe.recoverMigratedSlab57(mc, this::requireDesktopAccess); recoveredSurface.addProperty("sourceSha256", digest);
                    server(() -> { resetPlayer(); return null; });
                }
                if (recoverFamily56) {
                    var record = request.getAsJsonObject("plan").getAsJsonObject("recoverInternalBars56");
                    String relative = record.get("result").getAsString();
                    Path source = mc.gameDirectory.toPath().resolve(relative).normalize().toRealPath();
                    if (!relative.equals("packet-sessions/0056/native-result.json") || !source.startsWith(mc.gameDirectory.toPath().toRealPath())) throw new IllegalStateException("Unexpected internal-bars fixture provenance");
                    String digest = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source)));
                    if (!digest.equals(record.get("sha256").getAsString())) throw new IllegalStateException("56 fixture record changed");
                    recoveredSurface = ConstructionSurfaceProbe.recoverInternalBars56(mc, this::requireDesktopAccess); recoveredSurface.addProperty("sourceSha256", digest);
                    server(() -> { resetPlayer(); return null; });
                }
                if (recoverWood) {
                    var record = request.getAsJsonObject("plan").getAsJsonObject("recoverWoodBeforePlacement46");
                    String relative = record.get("result").getAsString();
                    Path source = mc.gameDirectory.toPath().resolve(relative).normalize().toRealPath();
                    if (!relative.equals("packet-sessions/0046/native-result.json") || !source.startsWith(mc.gameDirectory.toPath().toRealPath()))
                        throw new IllegalStateException("Unexpected interrupted woodworking provenance");
                    String digest = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source)));
                    if (!digest.equals(record.get("sha256").getAsString())) throw new IllegalStateException("Interrupted woodworking record changed");
                    recoveredSurface = ConstructionChiselJourney.recoverWoodBeforePlacement46(mc, this::requireDesktopAccess); recoveredSurface.addProperty("sourceSha256", digest);
                    server(() -> { resetPlayer(); return null; });
                }
                if (recoverPower) {
                    var record = request.getAsJsonObject("plan").getAsJsonObject("recoverPowerAfter44");
                    if (!record.get("result").getAsString().equals("packet-sessions/0044/native-result.json")) throw new IllegalStateException("Unexpected power recovery source");
                    var path = mc.gameDirectory.toPath().resolve(record.get("result").getAsString()).toRealPath();
                    if (!path.startsWith(mc.gameDirectory.toPath().toRealPath())) throw new IllegalStateException("Power recovery escaped ownedroot");
                    String digest = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)));
                    if (!digest.equals(record.get("sha256").getAsString())) throw new IllegalStateException("44 failure record changed");
                    recoveredSurface = ConstructionPowerJourney.recoverAfter44(mc, this::requireDesktopAccess); recoveredSurface.addProperty("sourceSha256", digest);
                    server(() -> { resetPlayer(); return null; });
                }
                boolean recoverFurniture = request.getAsJsonObject("plan").has("recoverFurnitureBeforeFirstAction");
                if (recoverFurniture) {
                    var record = request.getAsJsonObject("plan").getAsJsonObject("recoverFurnitureBeforeFirstAction");
                    if (!java.util.Set.of("packet-sessions/0039/native-result.json", "packet-sessions/0040/native-result.json", "packet-sessions/0041/native-result.json").contains(record.get("result").getAsString())) throw new IllegalStateException("Unexpected furniture recovery source");
                    var path = mc.gameDirectory.toPath().resolve(record.get("result").getAsString()).toRealPath();
                    if (!path.startsWith(mc.gameDirectory.toPath().toRealPath())) throw new IllegalStateException("Furniture recovery escaped owned root");
                    String digest = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)));
                    if (!digest.equals(record.get("sha256").getAsString())) throw new IllegalStateException("Furniture failure record changed");
                    recoveredSurface = ConstructionFurnitureJourney.recoverBeforeFirstAction(mc, this::requireDesktopAccess); recoveredSurface.addProperty("sourceSha256", digest);
                    server(() -> { resetPlayer(); return null; });
                }
                boolean recoverChisel = request.getAsJsonObject("plan").has("recoverInterruptedChiselBeforeClick");
                if (recoverChisel) {
                    var record = request.getAsJsonObject("plan").getAsJsonObject("recoverInterruptedChiselBeforeClick");
                    String relative = record.get("result").getAsString();
                    Path source = mc.gameDirectory.toPath().resolve(relative).normalize().toRealPath();
                    if (!relative.equals("packet-sessions/0037/native-result.json") || !source.startsWith(mc.gameDirectory.toPath().toRealPath()))
                        throw new IllegalStateException("Unexpected interrupted chisel provenance");
                    String digest = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source)));
                    if (!digest.equals(record.get("sha256").getAsString())) throw new IllegalStateException("Interrupted chisel record changed");
                    recoveredSurface = ConstructionChiselJourney.recoverBeforeFirstClick(mc, this::requireDesktopAccess); recoveredSurface.addProperty("sourceSha256", digest);
                    server(() -> { resetPlayer(); return null; });
                }
                if (recoverEffortless) {
                    var record = request.getAsJsonObject("plan").getAsJsonObject("recoverInterruptedEffortlessSetup");
                    String relative = record.get("result").getAsString();
                    Path source = mc.gameDirectory.toPath().resolve(relative).normalize().toRealPath();
                    if (!relative.equals("packet-sessions/0034/native-result.json") || !source.startsWith(mc.gameDirectory.toPath().toRealPath()))
                        throw new IllegalStateException("Unexpected interrupted fixture provenance");
                    String digest = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source)));
                    if (!digest.equals(record.get("sha256").getAsString())) throw new IllegalStateException("Interrupted fixture record changed");
                    recoveredSurface = ConstructionEffortlessProbe.recoverSetup(mc);
                    recoveredSurface.addProperty("sourceSha256", digest);
                    server(() -> { resetPlayer(); return null; });
                }
                if (recover) {
                    if (initializedFrom.get("inventoryItems").getAsInt() != 0 || initializedFrom.get("clientInventoryItems").getAsInt() != 0
                            || !initializedFrom.get("carriedEmpty").getAsBoolean() || initializedFrom.get("using").getAsBoolean()
                            || initializedFrom.get("clientUsing").getAsBoolean())
                        throw new IllegalStateException("Unexpected actor custody during interrupted station recovery");
                    recoveredSurface = ConstructionSurfaceProbe.recoverInterruptedDoor(mc);
                    server(() -> { resetPlayer(); return null; });
                }
                if (initialize) {
                    if (commonBench) mc.options.hideGui=false;
                    server(() -> {
                        var player = actor();
                        for (int x = -1; x <= 1; x++) for (int z = 1; z <= 3; z++)
                            player.serverLevel().setBlockAndUpdate(new BlockPos(x, 81, z), Blocks.SMOOTH_STONE.defaultBlockState());
                        resetPlayer(); return null;
                    });
                }
                if (startupRespawnRequested) server(() -> { resetPlayer(); return null; });
                initialized = true; step = initialize || recover || recoverEffortless || recoverChisel || recoverFurniture || recoverPower || recoverWood || recoverFamily56 || recoverMigration57 || recoverFixtureDrops72 || startupRespawnRequested || request.getAsJsonObject("plan").has("settleSurfaceStation") && request.getAsJsonObject("plan").get("settleSurfaceStation").getAsBoolean() ? -1 : 0; waited = 0;
                return;
            }
            if (++waited % 100 == 0) status("transition");
            if (waited > (prisonBench ? 1200 : index < planned.size() && java.util.Set.of("recipe_viewer_ready", "shader_pack_transition", "emi_groups_journey").contains(planned.get(index).getAsJsonObject().get("id").getAsString()) ? 1200 : 240)) throw new IllegalStateException("Native construction transition did not settle: case=" + index + " step=" + step);
            if (step == -1) {
                if (!snapshot().equals(planned.get(0).getAsJsonObject().get("baseline"))) return;
                step = 0; waited = 0;
            }
            if (index == planned.size()) { write(null); done = true; mc.stop(); return; }
            var plan = planned.get(index).getAsJsonObject();
            String id = plan.get("id").getAsString();
            if (step == 0) {
                current = new JsonObject(); current.addProperty("ordinal", index); current.addProperty("id", id);
                if (blocked) { current.addProperty("status", "not_run"); rows.add(current); current = null; index++; waited = 0; return; }
                var baseline = snapshot(); current.add("baseline", baseline);
                if (request.getAsJsonObject("plan").has("surfaceStation")) current.add("baselineEffects", ConstructionSurfaceProbe.effects(mc));
                if (!baseline.equals(plan.get("baseline"))) {
                    current.addProperty("actionStarted", false); current.addProperty("status", "blocked");
                    blocked = true; rows.add(current); current = null; index++; waited = 0; return;
                }
                if (!(prisonBench && PrisonFoundationJourney.CASES.contains(id)) && !java.util.Set.of("cnm_held_packet", "cnm_stale_menu", "cnm_spectator", "cnm_copycat_refusal", "recipe_viewer_ready", "emi_group_catalog", "emi_groups_journey", "construction_recipes", "copycat_roster", "retained_conversions", "surface_normal_panes", "surface_logged_panes", "surface_door_glass", "surface_door_stone", "surface_door_glass_ct_off", "surface_door_glass_below", "surface_door_glass_ct_off_below", "surface_door_glass_lower_toggle", "input_cnm_plain", "input_cnm_modified", "input_cnm_text", "ultramarine_content", "effortless_plain_cycle", "effortless_named_cycle", "effortless_permission_cycle", "effortless_redo_permission", "effortless_offset_cycle", "effortless_changed_target", "furniture_contracts", "observer_error_control", "ultramarine_chisel_journey", "hofurniture_storage_journey", "hofurniture_door_storage", "ultramarine_woodworking_journey", "refurbished_powered_workbench", "chalk_symbol_authority", "ultramarine_kiln_journey", "ultramarine_kiln_automation", "ultramarine_kiln_components", "sable_moving_plain", "sable_moving_mixed", "construction_saved_writer", "construction_saved_reader", "create_bearing_plain", "create_bearing_mixed", "create_bearing_linear", "sable_collision_custody", "construction_replay_seek", "construction_replay_consumer", "shader_pack_transition").contains(id) && !ConstructionSurfaceProbe.familyCase(id))
                    throw new IllegalArgumentException("Unsupported construction client case: " + id);
                current.addProperty("actionStarted", true);
                if (prisonBench) { prison.start(id); step = 110; waited = 0; return; }
                if (id.equals("construction_replay_consumer")) { replay = new ConstructionReplayJourney(mc, this::requireDesktopAccess, output, request.getAsJsonObject("plan").getAsJsonObject("replaySource"), request.getAsJsonObject("plan").get("replayDhExpected").getAsBoolean()); step = 101; waited = 0; return; }
                if (id.equals("construction_replay_seek")) { replay = new ConstructionReplayJourney(mc, this::requireDesktopAccess, output); step = 101; waited = 0; return; }
                if (id.equals("sable_collision_custody")) { collision = new ConstructionCollisionJourney(mc, this::requireDesktopAccess); step = 100; waited = 0; frames = 0; return; }
                if (id.equals("create_bearing_plain") || id.equals("create_bearing_mixed")) { create = new ConstructionCreateJourney(mc, this::requireDesktopAccess, id.endsWith("mixed")); step = 99; waited = 0; frames = 0; return; }
                if (id.equals("create_bearing_linear")) { create=new ConstructionCreateJourney(mc,this::requireDesktopAccess,false,true);step=99;waited=0;frames=0;return; }
                if (id.equals("construction_saved_writer") || id.equals("construction_saved_reader")) { saved = new ConstructionSavedJourney(mc, this::requireDesktopAccess, output, plan, id.endsWith("reader")); step = 98; waited = 0; return; }
                if (id.equals("sable_moving_plain") || id.equals("sable_moving_mixed")) { moving = new ConstructionMovingJourney(mc, this::requireDesktopAccess, id.endsWith("mixed")); step = 97; waited = 0; frames = 0; return; }
                if (id.equals("ultramarine_chisel_journey") || id.equals("ultramarine_woodworking_journey")) {
                    chisel = new ConstructionChiselJourney(mc, this::requireDesktopAccess, id.equals("ultramarine_woodworking_journey")); step = 50; waited = 0; frames = 0; return;
                }
                if (id.equals("hofurniture_storage_journey") || id.equals("hofurniture_door_storage")) { furniture = new ConstructionFurnitureJourney(mc, this::requireDesktopAccess, id.equals("hofurniture_door_storage")); step = 60; waited = 0; frames = 0; return; }
                if (id.equals("refurbished_powered_workbench")) { power = new ConstructionPowerJourney(mc, this::requireDesktopAccess); step = 70; waited = 0; frames = 0; return; }
                if (id.equals("ultramarine_kiln_journey")) { kiln = new ConstructionKilnJourney(mc, this::requireDesktopAccess); step = 90; waited = 0; frames = 0; return; }
                if (id.equals("ultramarine_kiln_automation") || id.equals("ultramarine_kiln_components")) { kilnAutomation = new ConstructionKilnAutomation(mc, this::requireDesktopAccess, id.endsWith("components"), plan.has("expectKilnComponentGuard") && plan.get("expectKilnComponentGuard").getAsBoolean()); step = 96; waited = 0; return; }
                if (id.equals("shader_pack_transition")) { shader = new ConstructionShaderJourney(mc, this::requireDesktopAccess, plan); step = 95; waited = 0; return; }
                if (id.equals("observer_error_control")) throw new IllegalStateException("construction-observer-error-control");
                if (id.startsWith("effortless_")) { ConstructionEffortlessProbe.setup(mc, id); step = 40; waited = 0; return; }
                if (id.startsWith("surface_")) {
                    if (ConstructionSurfaceProbe.familyCase(id) && plan.has("observeFamilyMesh") && plan.get("observeFamilyMesh").getAsBoolean())
                        ConstructionDoorMeshTrace.selectSurface(index, new BlockPos(6,83,0), design.inherent.skyweavecompat.client.TransparencyProfiles.publishedGeneration(), ConstructionSurfaceProbe.familyBlock(id));
                    if (Boolean.getBoolean("neighbors.probe.constructionDoorMesh") && id.startsWith("surface_door_"))
                        ConstructionDoorMeshTrace.select(index, new BlockPos(6, 83, 0), design.inherent.skyweavecompat.client.TransparencyProfiles.publishedGeneration());
                    ConstructionSurfaceProbe.setup(mc, id, plan); step = 20; waited = 0; return; }
                if (id.equals("recipe_viewer_ready")) { step = 10; waited = 0; return; }
                if (id.equals("chalk_symbol_authority")) {
                    var observed = new JsonObject(); current.add("observation", observed);
                    server(() -> {
                        try { ConstructionChalkProbe.run(actor(), observed); return null; }
                        catch (Exception failure) { throw new IllegalStateException("Native Chalk authority observation failed", failure); }
                    });
                    if (!plan.has("expectChalkGuard")) throw new IllegalArgumentException("Chalk case must state expected guard policy");
                    current.add("checks", ConstructionChalkProbe.checks(observed, plan.get("expectChalkGuard").getAsBoolean()));
                    step = 80; waited = 0; return;
                }
                if (id.equals("emi_groups_journey")) {
                    emi = new ConstructionEmiJourney(mc, output.resolve("cases").resolve(String.format("%04d", index)),
                            plan.has("reloadEmiResources") && plan.get("reloadEmiResources").getAsBoolean(),
                            plan.has("emiStart") ? plan.get("emiStart").getAsInt() : 0,
                            plan.has("emiFamilies") ? plan.getAsJsonArray("emiFamilies") : null);
                    step = 121; waited = 0; return;
                }
                if (id.equals("emi_group_catalog")) {
                    var observed = ConstructionEmiProbe.inspect(mc); current.add("observation", observed);
                    var checks = new JsonObject();
                    checks.addProperty("native_index_ready", observed.get("filteredStacks").getAsInt() > 1000);
                    checks.addProperty("native_groups_loaded", observed.getAsJsonArray("groups").size() >= 68);
                    checks.addProperty("macaw_modules_in_native_index", java.util.List.of("mcwwindows", "mcwdoors", "mcwbridges", "mcwfences", "mcwpaths", "mcwstairs").stream()
                            .allMatch(key -> observed.getAsJsonObject("targetNamespaces").has(key)));
                    finishObservation(checks); return;
                }
                if (id.equals("furniture_contracts")) {
                    var observed = ConstructionContentProbe.furnitureContracts(); current.add("observation", observed);
                    var checks = new JsonObject();
                    checks.addProperty("three_namespaces_loaded", ConstructionContentProbe.REQUIRED_RECIPE_NAMESPACES.stream()
                            .allMatch(name -> observed.getAsJsonObject("registeredByNamespace").has(name)));
                    checks.addProperty("functional_rows_observed", !observed.getAsJsonArray("functionalOrShaped").isEmpty());
                    finishObservation(checks); return;
                }
                if (id.equals("ultramarine_content")) {
                    var observed = ConstructionContentProbe.ultramarine(mc); current.add("observation", observed);
                    var checks = new JsonObject(); checks.addProperty("four_native_tools", observed.getAsJsonArray("tools").size() == 4);
                    checks.addProperty("six_food_definitions", observed.getAsJsonObject("foodDefinitions").size() == 6);
                    finishObservation(checks); return;
                }
                if (id.equals("construction_recipes") || id.equals("copycat_roster") || id.equals("retained_conversions")) {
                    var checks = new JsonObject();
                    if (id.equals("construction_recipes")) {
                        var observation = ConstructionContentProbe.recipes(mc); current.add("observation", observation);
                        checks.addProperty("viewer_loaded", ConstructionContentProbe.ready());
                        for (String namespace : ConstructionContentProbe.REQUIRED_RECIPE_NAMESPACES)
                            checks.addProperty(namespace, observation.getAsJsonObject("outputNamespaces").has(namespace));
                    } else if (id.equals("copycat_roster")) {
                        var observation = ConstructionContentProbe.copycats(mc); current.add("observation", observation);
                        checks.addProperty("registered_families", observation.getAsJsonArray("registered").size() > 20);
                        if (plan.has("expectCopycatRefusal")) {
                            boolean clean = true; int count = 0;
                            for (var entry : observation.getAsJsonArray("registered")) {
                                var row = entry.getAsJsonObject(); var name = row.get("id").getAsString();
                                if (name.startsWith("sim_copycats:") || name.startsWith("clutternomore:sim_copycats/")) {
                                    count++; clean &= row.getAsJsonArray("cnmShapeGroup").size() == 0;
                                }
                            }
                            checks.addProperty("copycat_groups_refused", clean && count >= 48);
                        }
                        checks.addProperty("viewer_loaded", ConstructionContentProbe.ready());
                    } else {
                        var observation = ClientTransparencyProbe.conversions(mc); current.add("observation", observation);
                        checks.addProperty("nine_native_conversions", observation.size() == 9);
                    }
                    finishObservation(checks); return;
                }
                specimen = new ItemStack(id.equals("cnm_copycat_refusal")
                        ? net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("sim_copycats:heavy_copycat"))
                        : Items.OAK_PLANKS, 7);
                specimen.set(DataComponents.CUSTOM_NAME, Component.literal("construction-network-component"));
                server(() -> {
                    var player = actor(); player.setItemInHand(InteractionHand.MAIN_HAND, specimen.copy());
                    if (id.equals("cnm_spectator")) player.setGameMode(GameType.SPECTATOR);
                    player.inventoryMenu.sendAllDataToRemote(); return null;
                });
                step = id.startsWith("input_cnm_") ? 30 : 1; waited = 0; return;
            }
            if (step == 110) {
                var checks = prison.tick(current);
                if (checks != null) finishObservation(checks);
                return;
            }
            if (step == 121) {
                int previous = emi.phase(); var checks = emi.tick(current);
                if (checks != null) { emi = null; finishObservation(checks); return; }
                if (previous != emi.phase()) { waited = 0; frames = 0; }
                return;
            }
            if (step == 100) {
                int previous = collision.phase(); var checks = collision.tick(current);
                if (checks != null) { collision = null; finishObservation(checks); return; }
                if (previous != collision.phase()) { waited = 0; frames = 0; }
                return;
            }
            if (step == 99) {
                int previous = create.phase(); var checks = create.tick(current);
                if (checks != null) { create = null; finishObservation(checks); return; }
                if (previous != create.phase()) { waited = 0; frames = 0; }
                return;
            }
            if (step == 98) {
                var checks = saved.tick(current);
                if (checks != null) { saved = null; finishObservation(checks); }
                return;
            }
            if (step == 97) {
                int previous = moving.phase(); var checks = moving.tick(current);
                if (checks != null) { moving = null; finishObservation(checks); return; }
                if (previous != moving.phase()) { waited = 0; frames = 0; }
                return;
            }
            if (step == 96) {
                int previous = kilnAutomation.phase(); var checks = kilnAutomation.tick(current);
                if (checks != null) { kilnAutomation = null; finishObservation(checks); return; }
                if (previous != kilnAutomation.phase()) waited = 0;
                return;
            }
            if (step == 70) {
                int previous = power.phase(); var checks = power.tick(current);
                if (checks != null) { power = null; finishObservation(checks); return; }
                if (previous != power.phase()) { waited = 0; frames = 0; }
                return;
            }
            if (step == 95) {
                var checks = shader.tick(current);
                if (checks != null) { shader = null; finishObservation(checks); }
                return;
            }
            if (step == 90) {
                int previous = kiln.phase(); var checks = kiln.tick(current);
                if (checks != null) { kiln = null; finishObservation(checks); return; }
                if (previous != kiln.phase()) { waited = 0; frames = 0; }
                return;
            }
            if (step == 60) {
                int previous = furniture.phase(); var checks = furniture.tick(current);
                if (checks != null) { furniture = null; finishObservation(checks); return; }
                if (previous != furniture.phase()) { waited = 0; frames = 0; }
                return;
            }
            if (step == 80) {
                var observed = ConstructionChalkProbe.resetObservation(mc); current.add("chalkResetObservation", observed);
                if (!ConstructionParticles.settled(observed.getAsJsonObject("particles")) || !observed.getAsJsonArray("activeChalkSounds").isEmpty()) return;
                var checks = current.getAsJsonObject("checks"); checks.addProperty("station_particles_and_chalk_sounds_settled", true);
                finishObservation(checks); return;
            }
            if (step == 50) {
                int previous = chisel.phase(); var checks = chisel.tick(current);
                if (checks != null) { chisel = null; finishObservation(checks); return; }
                if (previous != chisel.phase()) { waited = 0; frames = 0; }
                return;
            }
            if (step >= 40 && step <= 43) {
                var observed = ConstructionEffortlessProbe.state(mc);
                current.add("lastTransitionState", observed);
                if (step == 41 && id.equals("effortless_offset_cycle")) {
                    if (!current.has("offsetPrepared")) {
                        ConstructionEffortlessProbe.offset(mc); current.addProperty("offsetPrepared", true); waited = 0; return;
                    }
                    String offset = new net.minecraft.world.phys.Vec3(.25, 0, 0).toString();
                    if (!observed.get("offgridOffset").getAsString().equals(offset)
                            || !observed.get("clientOffgridOffset").getAsString().equals(offset)) return;
                }
                if (step == 41 && id.equals("effortless_changed_target")) {
                    if (!current.has("changedTargetPrepared")) {
                        ConstructionEffortlessProbe.changedTarget(mc); current.addProperty("changedTargetPrepared", true); waited = 0; return;
                    }
                    if (!observed.get("block").getAsString().equals("minecraft:chest") || !observed.get("clientBlock").getAsString().equals("minecraft:chest")) return;
                    current.add("placed", observed); handledBefore = ConstructionEffortlessProbe.handled.get();
                    ConstructionEffortlessProbe.history(false); step = 42; waited = 0; return;
                }
                if (step == 42 && id.equals("effortless_changed_target")) {
                    if (observed.get("handled").getAsLong() <= handledBefore || !observed.get("handledActorMatches").getAsBoolean()) return;
                    current.add("skipped", observed); var checks = new JsonObject();
                    checks.addProperty("native_history_handler", true);
                    checks.addProperty("changed_target_preserved", observed.get("block").getAsString().equals("minecraft:chest")
                            && observed.get("clientBlock").getAsString().equals("minecraft:chest") && observed.get("inventoryCount").getAsInt() == 6);
                    checks.addProperty("native_skip_pops_history", observed.getAsJsonObject("history").get("undoStacksSize").getAsInt() == 0
                            && observed.getAsJsonObject("history").get("redoStacksSize").getAsInt() == 1);
                    ConstructionEffortlessProbe.reset(mc); finishObservation(checks); return;
                }
                if (step == 42 && plan.has("expectHistoryRefusal") && plan.get("expectHistoryRefusal").getAsBoolean()
                        || step == 43 && plan.has("expectRedoRefusal") && plan.get("expectRedoRefusal").getAsBoolean()) {
                    if (observed.get("handled").getAsLong() <= handledBefore || !observed.get("handledActorMatches").getAsBoolean()) return;
                    boolean permission = id.equals("effortless_permission_cycle") || id.equals("effortless_redo_permission");
                    if (permission && (!observed.get("serverGameMode").getAsString().equals("adventure")
                            || !observed.get("clientGameMode").getAsString().equals("adventure"))) return;
                    current.add("refused", observed);
                    var placed = current.getAsJsonObject(step == 43 ? "undone" : "placed"); var checks = new JsonObject();
                    checks.addProperty("native_history_handler", true);
                    if (permission) checks.addProperty("native_permission_mode", true);
                    checks.addProperty("history_retained", placed.get("history").equals(observed.get("history")));
                    checks.addProperty("world_and_components_retained", java.util.List.of("block", "clientBlock", "inventoryCount", "clientInventoryCount", "namedCount", "stacks", "chestNamed", "offgridCellEmpty", "offgridOffset", "clientOffgridOffset").stream()
                            .allMatch(key -> placed.get(key).equals(observed.get(key))));
                    ConstructionEffortlessProbe.reset(mc); finishObservation(checks); return;
                }
                String block = id.equals("effortless_named_cycle") ? "minecraft:chest" : "minecraft:oak_slab";
                boolean empty = step == 40 || step == 42;
                int count = empty ? 7 : 6;
                String expected = empty ? "minecraft:air" : block;
                if (!observed.get("block").getAsString().equals(expected)
                        || !observed.get("clientBlock").getAsString().equals(expected)
                        || observed.get("inventoryCount").getAsInt() != count
                        || observed.get("clientInventoryCount").getAsInt() != count) return;
                if (step == 40) {
                    current.add("before", observed); ConstructionEffortlessProbe.place();
                } else if (step == 41) {
                    current.add("placed", observed);
                    if (id.equals("effortless_permission_cycle")) ConstructionEffortlessProbe.denyBuild(mc);
                    handledBefore = ConstructionEffortlessProbe.handled.get(); ConstructionEffortlessProbe.history(false);
                } else if (step == 42) {
                    current.add("undone", observed);
                    if (id.equals("effortless_redo_permission")) ConstructionEffortlessProbe.denyBuild(mc);
                    handledBefore = ConstructionEffortlessProbe.handled.get(); ConstructionEffortlessProbe.history(true);
                } else {
                    if (id.equals("effortless_offset_cycle") && !observed.get("offgridOffset").equals(observed.get("clientOffgridOffset"))) return;
                    current.add("redone", observed);
                    var checks = new JsonObject();
                    checks.addProperty("native_place_undo_redo", true);
                    checks.addProperty("native_count_conserved", true);
                    if (id.equals("effortless_offset_cycle")) checks.addProperty("native_offset_state_observed", true);
                    else checks.addProperty("no_offgrid_data", observed.get("offgridCellEmpty").getAsBoolean());
                    // Original component loss is recorded, not assumed to be repaired by this count control.
                    ConstructionEffortlessProbe.reset(mc); finishObservation(checks); return;
                }
                step++; waited = 0; return;
            }
            if (step == 30) {
                if (!ItemStack.matches(specimen, mc.player.getMainHandItem())) return;
                boolean altPair = plan.has("leftAltOwnerPair") && plan.get("leftAltOwnerPair").getAsBoolean();
                var observed = altPair ? ConstructionInputProbe.observeAltOwners(mc) : ConstructionInputProbe.observe(mc, id); current.add("observation", observed);
                var checks = new JsonObject();
                boolean repaired = plan.get("expectRepairedInput").getAsBoolean();
                checks.addProperty("held_item_preserved", observed.get("heldItemUnchanged").getAsBoolean());
                checks.addProperty("native_owner_observed", observed.get("nativeMappingAdmitted").getAsBoolean() != id.equals("input_cnm_modified"));
                boolean active = observed.get(id.equals("input_cnm_text") ? "iconsVisible" : "overlayOpened").getAsBoolean();
                checks.addProperty("explicit_control_expected", active == (id.equals("input_cnm_plain") || !repaired));
                for (var name : java.util.List.of("overlayReleased", "iconsReleased", "mappingRestored", "physicalInputRestored"))
                    checks.addProperty(name, observed.get(name).getAsBoolean());
                if (altPair) for (var name : java.util.List.of("plainEffortlessClosed", "plainReleaseClean", "modifierRouteExclusive", "repeatModifierRouteExclusive", "modifierFirstReleaseClean", "primaryFirstReleaseClean", "plainReopensAfterModified", "focusedTextProtected", "noRegisteredChordConflict"))
                    checks.addProperty(name, observed.get(name).getAsBoolean());
                finishObservation(checks); return;
            }
            if (step == 20) {
                if (!ConstructionSurfaceProbe.ready(mc, id)) return;
                if (plan.has("observeFamilyMesh") && plan.get("observeFamilyMesh").getAsBoolean()
                        && ConstructionSurfaceProbe.familyMeshes(mc,id).isEmpty()) return;
                current.add("nativeDoorModeActions", ConstructionSurfaceProbe.modeActions());
                if (!ConstructionSurfaceProbe.applyNativeDoorMode(mc, id, this::requireDesktopAccess)) return;
                current.add("observation", ConstructionSurfaceProbe.observe(mc, id));
                step = 22; waited = 0; frames = 0; surfaceCapture = false; return;
            }
            if (step == 22) {
                if (!surfaceCapture) return;
                var checks = new JsonObject(); checks.addProperty("native_subject_observed", true);
                checks.addProperty("ready_frame_captured", true);
                var lighting = current.getAsJsonObject("surfaceFrameEffects");
                checks.addProperty("fixed_fixture_lighting", lighting.get("dayTime").getAsLong() == 6000
                        && !lighting.get("raining").getAsBoolean() && !lighting.get("thundering").getAsBoolean()
                        && lighting.get("rainLevel").getAsFloat() == 0);
                if (plan.has("observeFamilyMesh") && plan.get("observeFamilyMesh").getAsBoolean()) {
                    var meshes=ConstructionSurfaceProbe.familyMeshes(mc,id);current.add("actualSodiumFamilyMeshes",meshes);
                    boolean encoded=!meshes.isEmpty();
                    for (var raw:meshes) for (var q:raw.getAsJsonObject().getAsJsonArray("submissions")) {
                        var quad=q.getAsJsonObject();encoded &= quad.has("nativeEncodedBytesBase64") && quad.get("originalPushReturned").getAsBoolean() && !quad.has("observationError");
                    }
                    checks.addProperty("native_material_mesh_encoded",encoded);
                    ConstructionDoorMeshTrace.stop();
                }
                if(plan.has("expectLinearRepair"))checks.addProperty("native_linear_repair_selection_expected",
                        current.getAsJsonObject("observation").get("linearCopiedMaterialsActive").getAsBoolean()==plan.get("expectLinearRepair").getAsBoolean());
                if (plan.has("expectShaders")) checks.addProperty("active_shader_state_expected",
                        lighting.get("nativeShaderPipelineActive").getAsBoolean() == plan.get("expectShaders").getAsBoolean());
                if (plan.has("expectShaderPack")) {
                    checks.addProperty("active_shader_pack_expected", lighting.get("nativeShaderPipelineActive").getAsBoolean()
                            && lighting.get("shaderPackObjectPresent").getAsBoolean()
                            && lighting.get("actualShaderPack").getAsString().equals(plan.get("expectShaderPack").getAsString())
                            && lighting.get("nativePipelineClass").getAsString().equals("net.irisshaders.iris.pipeline.IrisRenderingPipeline"));
                }
                if (plan.has("expectDoorCt")) {
                    var observed = current.getAsJsonObject("observation"); var expected = plan.getAsJsonArray("expectDoorCt");
                    var actual = observed.getAsJsonArray("doorCtStates"); boolean matches = expected.size() == 2 && actual.size() == 2;
                    for (int part = 0; matches && part < 2; part++) if (!expected.get(part).isJsonNull())
                        matches = actual.get(part).getAsBoolean() == expected.get(part).getAsBoolean();
                    checks.addProperty("native_door_mode_expected", matches);
                    checks.addProperty("native_sneak_released", observed.get("clientSneakReleased").getAsBoolean() && observed.get("serverSneakReleased").getAsBoolean());
                }
                if (plan.has("doorModeRoundTrip") && plan.get("doorModeRoundTrip").getAsBoolean()) {
                    var observed = current.getAsJsonObject("observation");
                    var actions = observed.getAsJsonArray("nativeModeActions"); int callbacks = 0;
                    for (var action : actions) if (action.getAsJsonObject().has("nativeResult")) callbacks++;
                    boolean fresh = true;
                    var currentMeshes = observed.getAsJsonArray("actualSodiumCompiledMeshes");
                    for (var mesh : currentMeshes) fresh &= mesh.getAsJsonObject().get("compileId").getAsInt() > observed.get("nativeModeMinimumCompileId").getAsInt();
                    checks.addProperty("native_door_fresh_mesh_after_mode", fresh && currentMeshes.size() == 2);
                    checks.addProperty("native_door_roundtrip_expected", observed.get("nativeModeRoundTripComplete").getAsBoolean()
                            && actions.size() == 4 && callbacks == 2);
                }
                if (plan.has("expectInterfaceCaps")) {
                    var observed = current.getAsJsonObject("observation");
                    var meshes = observed.getAsJsonArray("actualSodiumCompiledMeshes");
                    int caps = ConstructionDoorMeshTrace.interfaceCaps(meshes, 84);
                    observed.addProperty("actualEncodedInterfaceCaps", caps);
                    checks.addProperty("actual_terrain_mesh_compiled", meshes.size() == 2);
                    checks.addProperty("native_internal_caps_expected", plan.get("expectInterfaceCaps").getAsBoolean() ? caps > 0 : caps == 0);
                }
                if (plan.has("expectPreserveNativeFaces")) {
                    var observed = current.getAsJsonObject("observation"); boolean preserved = true;
                    for (var subject : observed.getAsJsonArray("subjects")) {
                        var phases = subject.getAsJsonObject().getAsJsonObject("cachePhases");
                        var finals = new java.util.ArrayList<com.google.gson.JsonElement>();
                        phases.getAsJsonArray("finalQuads").forEach(finals::add);
                        for (var originalFace : phases.getAsJsonArray("originalQuads")) preserved &= finals.remove(originalFace);
                    }
                    checks.addProperty("native_original_faces_preserved", preserved);
                }
                if (plan.has("expectConnections")) {
                    var observed = current.getAsJsonObject("observation");
                    boolean expected = plan.get("expectConnections").getAsBoolean();
                    checks.addProperty("scoped_neighbor_expected", observed.get("levelScopedNeighbor").equals(observed.get("sliceScopedNeighbor")) == expected);
                    var boundary = observed.getAsJsonObject("nativeModelDataBoundary");
                    checks.addProperty("native_boundary_expected", boundary.get("viewerInsideNativeBoundary").getAsBoolean() == expected);
                    checks.addProperty("scope_restored", observed.get("scopeRestored").getAsBoolean()
                            && boundary.get("scopeRestoredAfterNativeBoundary").getAsBoolean());
                    checks.addProperty("host_preserved", observed.get("sliceHostUnchangedOutsideScope").getAsBoolean());
                }
                current.add("actualMeshModelDataEntrances", ConstructionRenderWitness.snapshot());
                current.add("actualFusionCacheReads", ConstructionRenderWitness.fusionSnapshot());
                current.addProperty("capture", "cases/" + String.format("%04d", index) + "/surface.jpg");
                if (plan.has("expectFusion")) {
                    var observed = current.getAsJsonObject("observation"); boolean expected = plan.get("expectFusion").getAsBoolean();
                    checks.addProperty("fusion_lazy_expected", observed.get("fusionLazySliceNeighbor").equals(observed.get("levelScopedNeighbor")) == expected
                            && observed.get("fusionLazyLevelNeighbor").equals(observed.get("levelScopedNeighbor")) == expected);
                    var fault = observed.getAsJsonObject("fusionReaderFault");
                    checks.addProperty("fusion_failure_restored", fault.get("sameException").getAsBoolean() && fault.get("scopeRestored").getAsBoolean()
                            && fault.get("viewerInsideFault").getAsBoolean() == expected);
                }
                current.add("surfaceFixtureTeardown", ConstructionSurfaceProbe.reset(mc)); finishObservation(checks); return;
            }
            if (step == 10) {
                if (!ConstructionContentProbe.ready()) return;
                current.add("observation", ConstructionContentProbe.readiness());
                var checks = new JsonObject(); checks.addProperty("emi_loaded", true); checks.addProperty("jei_runtime_ready", true);
                finishObservation(checks); return;
            }
            if (step == 1) {
                if (!ItemStack.matches(mc.player.getMainHandItem(), specimen) || mc.player.isSpectator() != id.equals("cnm_spectator")) return;
                int target = ShapeMap.getShapes(Items.OAK_PLANKS).indexOf(Items.OAK_SLAB);
                if (target < 0) throw new IllegalStateException("Native synchronized oak slab group missing");
                handledBefore = ConstructionPacketWitness.count.get();
                var packet = new ChangeShape(id.equals("cnm_stale_menu") ? 12345 : 0,
                        id.equals("cnm_stale_menu") ? 36 : ChangeShape.HELD, target);
                ClutterNoMoreNetwork.sendToServer(ClutterNoMoreNetwork.CHANGE_SHAPE, packet);
                step = 2; waited = 0; return;
            }
            if (step == 2) {
                var observed = ConstructionPacketWitness.last;
                if (ConstructionPacketWitness.count.get() <= handledBefore || observed == null || !observed.actor().equals(mc.player.getUUID())) return;
                ItemStack held = server(() -> actor().getMainHandItem().copy());
                if (!ItemStack.matches(mc.player.getMainHandItem(), held)) return;
                boolean converted = id.equals("cnm_held_packet");
                var checks = new JsonObject(); checks.addProperty("handler_observed", true);
                checks.addProperty("native_outcome", held.is(converted ? Items.OAK_SLAB : specimen.getItem()) && held.getCount() == 7);
                checks.addProperty("components", held.getComponentsPatch().equals(specimen.getComponentsPatch()));
                checks.addProperty("client_matches", ItemStack.matches(mc.player.getMainHandItem(), held));
                current.add("checks", checks);
                current.addProperty("serverHandled", ConstructionPacketWitness.count.get());
                current.addProperty("serverItem", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(held.getItem()).toString());
                current.addProperty("serverCount", held.getCount()); current.addProperty("status", checks.entrySet().stream().allMatch(e -> e.getValue().getAsBoolean()) ? "pass" : "fail");
                server(() -> { resetPlayer(); return null; }); step = 3; waited = 0; return;
            }
            var reset = snapshot();
            if (!reset.equals(plan.get("reset")) && waited < 120) return;
            current.add("reset", reset); if (!reset.equals(plan.get("reset"))) blocked = true;
            rows.add(current); current = null; index++; step = 0; waited = 0;
        } catch (Throwable failure) { fail(failure); }
    }

    private void finishObservation(JsonObject checks) throws Exception {
        current.add("checks", checks);
        current.addProperty("status", checks.entrySet().stream().allMatch(e -> e.getValue().getAsBoolean()) ? "pass" : "fail");
        current.add("actorBeforeFixtureReset", snapshot());
        server(() -> { resetPlayer(); return null; }); step = 3; waited = 0;
    }

    private void recoverStartupDeath50() throws Exception {
        if (startupRespawnRequested) return;
        if (!request.getAsJsonObject("plan").has("recoverDeadFixture50")) throw new IllegalStateException("Dead startup actor was not selected for recovery");
        if (!"Construction7".equals(mc.getUser().getName()) || !mc.player.getUUID().toString().equals("11111111-2222-3333-4444-555555555557"))
            throw new IllegalStateException("Death recovery is restricted to the exact owned actor");
        var record = request.getAsJsonObject("plan").getAsJsonObject("recoverDeadFixture50");
        String relative = record.get("result").getAsString();
        Path root = mc.gameDirectory.toPath().toRealPath(), source = root.resolve(relative).normalize().toRealPath();
        if (!relative.equals("packet-sessions/0050/native-result.json") || !source.startsWith(root)) throw new IllegalStateException("Unexpected dead-fixture provenance");
        String digest = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source)));
        if (!digest.equals(record.get("sha256").getAsString())) throw new IllegalStateException("Startup50 record changed");
        var state = snapshot();
        for (String key : java.util.List.of("inventoryItems", "clientInventoryItems", "stationBlocks", "stationOverlays", "stationBlockEntities", "clientStationBlocks", "clientStationOverlays", "clientStationBlockEntities"))
            if (state.get(key).getAsInt() != 0) throw new IllegalStateException("Unexpected custody or station state before native respawn: " + state);
        if (state.get("alive").getAsBoolean() || state.get("clientAlive").getAsBoolean()
                || !state.get("carriedEmpty").getAsBoolean() || !mc.player.containerMenu.getCarried().isEmpty()
                || !server(() -> actor().experienceLevel == 0 && actor().totalExperience == 0 && actor().getVehicle() == null))
            throw new IllegalStateException("Startup50 actor is not the exact empty dead fixture");
        String label = Component.translatable("deathScreen.respawn").getString();
        var button = mc.screen.children().stream().filter(x -> x instanceof net.minecraft.client.gui.components.Button)
                .map(x -> (net.minecraft.client.gui.components.Button) x)
                .filter(x -> x.active && x.visible && x.getMessage().getString().equals(label)).findFirst().orElse(null);
        if (button == null) return;
        recoveredSurface = new JsonObject(); recoveredSurface.addProperty("kind", "exact50-empty-owned-actor-native-respawn");
        recoveredSurface.addProperty("sourceSha256", digest); recoveredSurface.add("beforeNativeRespawn", state);
        recoveredSurface.addProperty("gameplayRecoveryQualification", false);
        startupRespawnRequested = true; button.onPress();
    }

    private void status(String state) {
        var value = new JsonObject(); value.addProperty("state", state); value.addProperty("case", index);
        value.addProperty("step", step); value.addProperty("waitedTicks", waited);
        value.addProperty("pid", ProcessHandle.current().pid());
        value.addProperty("screenClass", mc.screen == null ? "none" : mc.screen.getClass().getName());
        if (mc.player != null) value.addProperty("clientHealth", mc.player.getHealth());
        try { ProbeStateFiles.write(output.resolve("native-status.json"), value.toString()); }
        catch (Exception failure) { throw new IllegalStateException("Cannot retain packet readiness", failure); }
    }

    private void requireDesktopAccess() throws Exception {
        Path root = mc.gameDirectory.toPath().toRealPath();
        Path path = root.resolve("construction-review-lease.json");
        if (!Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS) || Files.size(path) > 4096 || !path.toRealPath().getParent().equals(root))
            throw new IllegalStateException("Construction desktop access is unavailable");
        var lease = com.google.gson.JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        long now = System.currentTimeMillis();
        long expires = lease.get("expiresEpochMillis").getAsLong();
        if (!request.get("sessionId").getAsString().equals(lease.get("sessionId").getAsString())
                || !lease.get("allowed").getAsBoolean() || expires < now || expires > now + 95_000)
            throw new IllegalStateException("Construction desktop access expired, paused, or changed");
    }

    private void borrowCommonActor() throws Exception {
        borrowedCamera = mc.options.getCameraType(); borrowedGui = mc.options.hideGui;
        server(() -> {
            var p = actor();
            if (p.containerMenu != p.inventoryMenu || !p.containerMenu.getCarried().isEmpty() || p.isUsingItem() || p.getVehicle()!=null || !p.getPassengers().isEmpty())
                throw new IllegalStateException("Cannot borrow common actor with active menu/cursor/use/attachment");
            if (p.serverLevel().getSeed()!=1527L || p.serverLevel().getChunkSource().getGenerator().getClass()!=net.minecraft.world.level.levelgen.FlatLevelSource.class)
                throw new IllegalStateException("Common construction fixture requires the existing native flat seed1527 world");
            if (!p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new net.minecraft.world.phys.AABB(-1,80,1,2,84,4)).isEmpty())
                throw new IllegalStateException("Common initialization area contains items; no mutation");
            for (int x=-1;x<=1;x++) for (int z=1;z<=3;z++) {
                var at = new BlockPos(x,81,z);
                if (!p.serverLevel().getBlockState(at).isAir() || p.serverLevel().getBlockEntity(at)!=null)
                    throw new IllegalStateException("Common initialization pad is occupied; no mutation: " + at);
            }
            borrowedPosition=p.position(); borrowedVelocity=p.getDeltaMovement(); borrowedMode=p.gameMode.getGameModeForPlayer();
            borrowedYaw=p.getYRot();borrowedPitch=p.getXRot();borrowedHealth=p.getHealth();borrowedFall=p.fallDistance;
            borrowedFlying=p.getAbilities().flying;borrowedSelected=p.getInventory().selected;
            borrowedFood=new net.minecraft.nbt.CompoundTag();p.getFoodData().addAdditionalSaveData(borrowedFood);
            var inventory=p.getInventory().save(new net.minecraft.nbt.ListTag());
            var saved=new net.minecraft.nbt.CompoundTag();saved.put("Inventory",inventory.copy());saved.putInt("SelectedItemSlot",borrowedSelected);
            saved.putString("Actor",p.getUUID().toString());
            try { Files.writeString(output.resolve("common-actor-inventory-before.snbt"),saved.toString(),java.nio.file.StandardOpenOption.CREATE_NEW); }
            catch(java.io.IOException error){throw new IllegalStateException("Cannot preserve common custody; no actor mutation",error);}
            borrowedInventory=inventory.copy();p.getInventory().clearContent();p.inventoryMenu.broadcastChanges();return null;
        });
    }
    private void restoreCommonActor() throws Exception {
        if (borrowedInventory==null)return;
        server(() -> {
            var p=actor();
            if(p.containerMenu!=p.inventoryMenu||!p.containerMenu.getCarried().isEmpty()||!p.getInventory().isEmpty())
                throw new IllegalStateException("Unresolved common custody; inspect preserved original before restoring");
            for(int x=-1;x<=1;x++)for(int z=1;z<=3;z++){
                var at=new BlockPos(x,81,z);var state=p.serverLevel().getBlockState(at);
                if(!state.isAir()&&!state.is(Blocks.SMOOTH_STONE)||p.serverLevel().getBlockEntity(at)!=null)
                    throw new IllegalStateException("Common initialization pad changed; preserve for review: "+at);
            }
            p.setGameMode(borrowedMode);p.getAbilities().flying=borrowedFlying;p.onUpdateAbilities();
            p.connection.teleport(borrowedPosition.x,borrowedPosition.y,borrowedPosition.z,borrowedYaw,borrowedPitch);
            p.setHealth(borrowedHealth);p.getFoodData().readAdditionalSaveData(borrowedFood);p.fallDistance=borrowedFall;p.setDeltaMovement(borrowedVelocity);
            p.getInventory().load(borrowedInventory.copy());p.getInventory().selected=borrowedSelected;p.inventoryMenu.broadcastChanges();
            if(!p.getInventory().save(new net.minecraft.nbt.ListTag()).equals(borrowedInventory))throw new IllegalStateException("Common inventory restoration differs");
            for(int x=-1;x<=1;x++)for(int z=1;z<=3;z++)p.serverLevel().setBlock(new BlockPos(x,81,z),Blocks.AIR.defaultBlockState(),2);
            return null;
        });
        mc.options.hideGui=borrowedGui;mc.options.setCameraType(borrowedCamera);borrowedInventory=null;
    }

    private void resetPlayer() {
        if (prisonBench) { prison.reset(); return; }
        var player = actor(); if (!player.isAlive()) throw new IllegalStateException("Dead actor requires an explicit native respawn; refusing fixture reset");
        player.closeContainer(); player.stopUsingItem(); player.getInventory().clearContent();
        player.inventoryMenu.setCarried(ItemStack.EMPTY); player.getInventory().selected = 0;
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(0));
        player.setGameMode(GameType.SURVIVAL); player.teleportTo(0.5, 82, 2.5);
        // Test setup/teardown only, after outcome capture; never immunity or healing during an action.
        player.setHealth(player.getMaxHealth()); player.getFoodData().setFoodLevel(20); player.getFoodData().setSaturation(5);
        player.resetFallDistance(); player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(player));
        player.inventoryMenu.sendAllDataToRemote();
    }

    private JsonObject snapshot() throws Exception {
        if (prisonBench) return prison.snapshot();
        JsonObject result = server(() -> {
            var player = actor(); var value = new JsonObject(); int count = 0;
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) count += player.getInventory().getItem(slot).getCount();
            value.addProperty("inventoryItems", count); value.addProperty("using", player.isUsingItem());
            value.addProperty("carriedEmpty", player.containerMenu.getCarried().isEmpty());
            value.addProperty("spectator", player.isSpectator()); value.addProperty("selected", player.getInventory().selected);
            value.addProperty("gameMode", player.gameMode.getGameModeForPlayer().getName());
            value.addProperty("alive", player.isAlive()); value.addProperty("health", player.getHealth()); value.addProperty("food", player.getFoodData().getFoodLevel());
            value.addProperty("fallDistance", player.fallDistance);
            value.addProperty("ownedFixtureGlassItems", ConstructionMovingJourney.fixtureMaterialDrops(player.serverLevel()).stream().mapToInt(i -> i.getItem().getCount()).sum());
            return value;
        });
        int clientItems = 0;
        for (int slot = 0; slot < mc.player.getInventory().getContainerSize(); slot++) clientItems += mc.player.getInventory().getItem(slot).getCount();
        result.addProperty("clientInventoryItems", clientItems); result.addProperty("clientUsing", mc.player.isUsingItem());
        result.addProperty("clientSelected", mc.player.getInventory().selected);
        result.addProperty("clientAlive", mc.player.isAlive()); result.addProperty("clientHealth", mc.player.getHealth()); result.addProperty("clientFood", mc.player.getFoodData().getFoodLevel());
        result.addProperty("clientFallDistance", mc.player.fallDistance);
        result.addProperty("clientGameMode", mc.gameMode.getPlayerMode().getName());
        result.addProperty("clientOwnedFixtureGlassItems", ConstructionMovingJourney.fixtureMaterialDrops(mc.level).stream().mapToInt(i -> i.getItem().getCount()).sum());
        result.addProperty("screenNone", mc.screen == null);
        if (request.getAsJsonObject("plan").has("surfaceStation"))
            for (var entry : ConstructionSurfaceProbe.state(mc).entrySet()) result.add(entry.getKey(), entry.getValue());
        if (request.getAsJsonObject("plan").has("surfaceStation")) result.addProperty("guiHidden", mc.options.hideGui);
        if (request.getAsJsonObject("plan").has("surfaceStation")) result.addProperty("surfaceEffectsQuiet", ConstructionSurfaceProbe.effectsQuiet(ConstructionSurfaceProbe.effects(mc)));
        return result;
    }

    private void fail(Throwable failure) {
        if (done) return;
        if (prisonBench && prison != null) prison.stopInput();
        done = true;
        if (current != null) {
            boolean started = current.has("actionStarted") && current.get("actionStarted").getAsBoolean();
            current.addProperty("actionStarted", started);
            current.addProperty("error", failure.toString()); current.addProperty("status", started ? "error" : "blocked");
            var checks = current.has("checks") ? current.getAsJsonObject("checks") : new JsonObject();
            current.add("checks", checks); var unavailable = new JsonArray();
            for (var check : planned.get(index).getAsJsonObject().getAsJsonArray("checks"))
                if (!checks.has(check.getAsString())) unavailable.add(check.getAsString());
            current.add("checksUnavailable", unavailable);
            try { current.add("reset", snapshot()); }
            catch (Throwable unavailableState) { current.addProperty("resetUnavailable", unavailableState.toString()); }
            rows.add(current); current = null;
        } else if (rows.size() < planned.size()) {
            var row = new JsonObject(); row.addProperty("ordinal", rows.size());
            row.addProperty("id", planned.get(rows.size()).getAsJsonObject().get("id").getAsString());
            row.addProperty("status", "blocked"); row.addProperty("actionStarted", false); row.addProperty("error", failure.toString());
            row.addProperty("baselineUnavailable", true); rows.add(row);
        }
        while (rows.size() < planned.size()) {
            var row = new JsonObject(); row.addProperty("ordinal", rows.size());
            row.addProperty("id", planned.get(rows.size()).getAsJsonObject().get("id").getAsString());
            row.addProperty("status", "not_run"); rows.add(row);
        }
        write(failure); mc.stop();
    }

    private void write(Throwable failure) {
        JsonObject result = new JsonObject(); result.addProperty("schemaVersion", 1);
        result.addProperty("sessionId", request.get("sessionId").getAsString()); result.addProperty("planSha256", request.get("planSha256").getAsString());
        result.addProperty("pid", ProcessHandle.current().pid()); result.add("cases", rows); result.add("beforeInitialization", initializedFrom); result.add("explicitInterruptedStationRecovery", recoveredSurface);
        if (commonBench) {
            result.add("initialCopycatRoster",initialRoster);
            if (borrowedInventory!=null) try { restoreCommonActor(); result.addProperty("commonActorRestored",true); }
            catch (Throwable error) {
                result.addProperty("commonActorRestorePending",error.toString()); if(failure==null)failure=error;else failure.addSuppressed(error);
                // A passing case list cannot hide a failed terminal custody restoration.
                if (!rows.isEmpty()) {
                    var last=rows.get(rows.size()-1).getAsJsonObject();
                    if (last.has("actionStarted")&&last.get("actionStarted").getAsBoolean()&&last.has("checks")) {
                        last.addProperty("status","error");
                        last.addProperty("error",(last.has("error")?last.get("error").getAsString()+"; ":"")+"Actor restoration pending: "+error);
                        if(!last.has("checksUnavailable"))last.add("checksUnavailable",new JsonArray());
                    }
                }
            } else result.addProperty("commonActorRestoration","not_attempted_no_borrowed_custody");
        }
        result.addProperty("scope", "Actual integrated native packet/recipe/catalogue checks and explicitly identified placed-surface observations. Captures require separate visual review. No TCP, physical key gesture, moving-frame or full P5 acceptance.");
        if (failure != null) result.addProperty("error", failure.toString());
        try {
            Path root=mc.gameDirectory.toPath().toRealPath();
            if(!request.equals(AnimationPacketIO.read(root,output.resolve("request.json").toString())))throw new IllegalStateException("Construction request changed before publication");
            Files.writeString(output.resolve("native-result.json"),new GsonBuilder().setPrettyPrinting().create().toJson(result),java.nio.file.StandardOpenOption.CREATE_NEW);
        }
        catch (Exception error) { throw new IllegalStateException("Cannot retain client construction result", error); }
    }
}
