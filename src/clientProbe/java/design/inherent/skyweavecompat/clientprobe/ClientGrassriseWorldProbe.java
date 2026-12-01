/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;
import net.irisshaders.iris.Iris;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Passive native chunk-mesh witness and a fresh, visible grass patch; never included in the product. */
public final class ClientGrassriseWorldProbe {
    private record Source(BlockPos position, String model, Stage stage) {}
    private static final Source NONE = new Source(null, "", null);
    private static final ThreadLocal<ArrayDeque<Source>> SOURCES = ThreadLocal.withInitial(ArrayDeque::new);
    /** Each worker keeps the stage that owned its model call, even during reload. */
    public static final class Stage {
        private final AtomicLong QUADS = new AtomicLong(), BLADES = new AtomicLong(), APPROVED = new AtomicLong(), MARKED = new AtomicLong();
        private final AtomicLong BASE_MARKED = new AtomicLong(), BLADE_SAMPLES = new AtomicLong(), BASE_SAMPLES = new AtomicLong();
        private final ConcurrentLinkedQueue<JsonObject> SAMPLES = new ConcurrentLinkedQueue<>();
    }
    private static volatile Stage currentStage = new Stage();
    public record Capture(Stage stage, int expectedId, boolean blade, boolean marked, JsonObject row) {}
    private static final ConcurrentLinkedQueue<String> ERRORS = new ConcurrentLinkedQueue<>();
    private final Path root = FMLPaths.GAMEDIR.get().toAbsolutePath().normalize();
    private final JsonObject report = new JsonObject();
    private final List<String> sequence;
    private final List<String> expectedFilePacks;
    private final boolean uniformHands;
    private final JsonArray epochs = new JsonArray();
    private String shader;
    private int epoch;
    private Object originalLevel, originalPlayer;
    private CompletableFuture<Void> resourceReload;
    private boolean opened, ready, photoRequested, finished;
    private volatile boolean placed, photoReady;
    private volatile Throwable serverFailure;
    private int ticks, wait, frames;

    ClientGrassriseWorldProbe() {
        try {
            Path marker = root.resolve("grassrise-world-fixture.json");
            check(root.getFileName().toString().startsWith("skyweave-grassrise-") && Files.isRegularFile(marker)
                    && Files.size(marker) < 4096, "Require owned Grassrise fixture");
            var input = JsonParser.parseString(Files.readString(marker)).getAsJsonObject();
            check(input.get("owner").getAsString().equals("portfolio8-grassrise-world"), "Wrong fixture owner");
            uniformHands = input.has("uniformHands") && input.get("uniformHands").getAsBoolean();
            check(!uniformHands || Boolean.getBoolean("skyweave_compat.probe.rendererUniforms"), "Uniform witness required");
            var selections = new ArrayList<String>();
            if (input.has("sequence")) input.getAsJsonArray("sequence").forEach(value -> selections.add(value.getAsString()));
            else selections.add(input.get("shader").getAsString());
            check(!selections.isEmpty() && selections.size() <= 8, "Bounded shader sequence required");
            for (String selection : selections) check(selection.equals("off") || (!selection.contains("/") && !selection.contains("\\")
                    && Files.isRegularFile(root.resolve("shaderpacks").resolve(selection))), "Expected staged shader");
            sequence = List.copyOf(selections);shader = sequence.getFirst();
            var filePacks = new ArrayList<String>();
            if (input.has("expectedFilePacks")) input.getAsJsonArray("expectedFilePacks").forEach(value -> filePacks.add(value.getAsString()));
            check(filePacks.size() <= 128 && filePacks.stream().allMatch(id -> id.startsWith("file/")), "Expected authored file-pack identities");
            expectedFilePacks = List.copyOf(filePacks);
            report.add("input", input);
        } catch (Exception failure) { throw new IllegalStateException(failure); }
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener(this::serverTick);
        NeoForge.EVENT_BUS.addListener(this::frame);
    }

    public static void begin(BakedModel model, BlockState state, BlockPos position) {
        boolean patch = state.is(Blocks.GRASS_BLOCK) && position.getY() == 80 && position.getX() >= 2
                && position.getX() <= 13 && position.getZ() >= 2 && position.getZ() <= 13;
        SOURCES.get().push(patch ? new Source(position.immutable(), model.getClass().getName(), currentStage) : NONE);
    }
    public static void end(Object renderer) {
        var stack = SOURCES.get();var source = stack.pop();
        if (source != NONE) try {
            if ((int) field(renderer, "overrideId") != -1) error("Native Iris material override retained after renderModel");
        } catch (ReflectiveOperationException failure) { error(failure.toString()); }
        if (stack.isEmpty()) SOURCES.remove();
    }
    public static Capture beginQuad(Object renderer, Object quad, float[] brightness) {
        var stack = SOURCES.get();var source = stack.peek();if (source == null || source == NONE) return null;
        var stage = source.stage();long index = stage.QUADS.incrementAndGet();
        try {
            java.lang.reflect.Method getter;
            try { getter = quad.getClass().getMethod("sodium$getY", int.class); }
            catch (NoSuchMethodException stable) { getter = quad.getClass().getMethod("getY", int.class); }
            float maximum = Float.NEGATIVE_INFINITY;var y = new JsonArray();
            for (int vertex = 0; vertex < 4; vertex++) { float value = (float) getter.invoke(quad, vertex);maximum = Math.max(maximum, value);y.add(value); }
            boolean blade = maximum > 1.0001f;
            boolean approved;
            try { approved = (boolean) field(renderer, "grassriseShaders$approved"); }
            catch (NoSuchFieldException absent) { approved = false; }
            boolean override = (boolean) field(renderer, "hasOverride");
            int overrideId = (int) field(renderer, "overrideId"), blockId = (int) field(renderer, "blockId");
            // Iris chooses overrideId >= 0; hasOverride is an unrelated retained field.
            int expectedId = overrideId >= 0 ? overrideId : blockId;
            boolean marked = overrideId >= 0 && (overrideId & 0x40000000) != 0;
            if (blade) stage.BLADES.incrementAndGet();if (approved && blade) stage.APPROVED.incrementAndGet();
            JsonObject row = null;
            if ((blade ? stage.BLADE_SAMPLES.getAndIncrement() < 48 : stage.BASE_SAMPLES.getAndIncrement() < 8)) {
                row = new JsonObject();row.addProperty("quad", index);row.addProperty("position", source.position().toShortString());
                row.addProperty("model", source.model());row.addProperty("thread", Thread.currentThread().getName());row.add("localY", y);
                row.addProperty("approved", approved);row.addProperty("hasOverride", override);row.addProperty("overrideId", overrideId);row.addProperty("blockId", blockId);
                row.addProperty("blade", blade);row.addProperty("expectedVertexBlockId", expectedId);
                row.addProperty("nativeGrassriseCall", Arrays.stream(Thread.currentThread().getStackTrace())
                        .anyMatch(frame -> frame.getMethodName().contains("grassriseShaders$mark")));
                row.addProperty("quadGetter", getter.getName());
                var light = new JsonArray();if (brightness != null) for (float value : brightness) { check(Float.isFinite(value), "Nonfinite native brightness");light.add(value); }
                row.add("nativeBrightness", light);
            }
            return new Capture(stage, expectedId, blade, marked, row);
        } catch (ReflectiveOperationException | RuntimeException | AssertionError failure) { error(failure.toString());return null; }
    }
    public static void endQuad(Object renderer, Capture capture) {
        if (capture == null) return;
        try {
            var vertices = (Object[]) field(renderer, "vertices");check(vertices.length == 4, "Native vertex count changed");
            var ids = new JsonArray();
            for (Object vertex : vertices) {
                int actual = ((net.irisshaders.iris.vertices.sodium.terrain.ChunkVertexExtension) vertex).getBlockId();
                check(actual == capture.expectedId(), "Original Iris writer vertex ID differs: " + actual + " != " + capture.expectedId());ids.add(actual);
            }
            if (capture.marked()) { if (capture.blade()) capture.stage().MARKED.incrementAndGet();else capture.stage().BASE_MARKED.incrementAndGet(); }
            if (capture.row() != null) { capture.row().add("nativeVertexBlockIds", ids);capture.stage().SAMPLES.add(capture.row()); }
        } catch (ReflectiveOperationException | RuntimeException | AssertionError failure) { error(failure.toString()); }
    }
    private static Object field(Object instance, String name) throws ReflectiveOperationException {
        var field = instance.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(instance);
    }
    private static void error(String message) { if (ERRORS.size() < 8) ERRORS.add(message); }

    private void tick(ClientTickEvent.Post event) {
        if (finished) return;var mc = Minecraft.getInstance();
        try {
            if (++ticks > 2400) throw new AssertionError("Native grass fixture timed out");
            if (serverFailure != null) throw new AssertionError("Native scene failed", serverFailure);
            if (!opened && mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
                opened = true;check(!Files.exists(root.resolve("saves/grassrise-native-world")), "Fresh world required");
                mc.options.pauseOnLostFocus = false;mc.options.renderDistance().set(3);mc.options.simulationDistance().set(5);
                mc.options.hideGui = !uniformHands;mc.options.bobView().set(false);
                selectShader();
                mc.createWorldOpenFlows().createFreshLevel("grassrise-native-world",
                        new LevelSettings("Native grass fixture", GameType.CREATIVE, false, Difficulty.PEACEFUL,
                                true, new GameRules(), WorldDataConfiguration.DEFAULT), new WorldOptions(42, false, false),
                        registries -> registries.registryOrThrow(Registries.WORLD_PRESET).get(ResourceLocation.withDefaultNamespace("flat")).createWorldDimensions(), mc.screen);
            }
            if (!placed || mc.player == null || mc.level == null || mc.getOverlay() != null) return;
            if (mc.screen != null) return;
            if (originalLevel == null) { originalLevel = mc.level;originalPlayer = mc.player; }
            check(mc.level == originalLevel && mc.player == originalPlayer, "Shader changes must retain the native level and player");
            if (resourceReload != null) {
                if (!resourceReload.isDone()) return;
                resourceReload.join();resourceReload = null;mc.levelRenderer.allChanged();wait = 0;frames = 0;
            }
            if (++wait < 60) return;
            if (Iris.getStoredError().isPresent()) throw new AssertionError("Native shader error: " + Iris.getStoredError().orElseThrow());
            boolean terrain = (boolean) Class.forName("net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer")
                    .getMethod("isTerrainRenderComplete").invoke(Class.forName("net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer").getMethod("instance").invoke(null));
            if (!ERRORS.isEmpty()) throw new AssertionError(ERRORS.toString());
            var stage = currentStage;
            if (!terrain || stage.BLADES.get() < 8 || frames < 10) return;
            if (uniformHands && !ClientRendererUniformProbe.hands(mc)) return;
            if (Boolean.getBoolean("skyweave_compat.probe.veilFramebuffer") && !ClientVeilFramebufferProbe.ready()) return;
            check(Iris.isPackInUseQuick() == !shader.equals("off"), "Unexpected native shader owner");
            if (!expectedFilePacks.isEmpty()) check(mc.getResourcePackRepository().getSelectedIds().stream()
                    .filter(id -> id.startsWith("file/")).toList().equals(expectedFilePacks), "Authored file packs changed or disappeared");
            check(shader.equals("off") || Iris.getCurrentPackName().equals(shader), "Expected current shader archive");
            check(stage.APPROVED.get() > 0 && stage.SAMPLES.stream().anyMatch(row -> row.get("nativeGrassriseCall").getAsBoolean()), "Actual native approved blade emitter required");
            check(stage.BASE_MARKED.get() == 0, "Ordinary base faces must not receive blade markers");
            boolean marking = dev.grassrise.betterlighting.shader.RuntimeGate.shouldMarkGrassriseGeometry();
            if (!shader.equals("off")) check(marking && stage.MARKED.get() == stage.BLADES.get(), "Every native blade must carry the active shadow marker");
            else check(!marking && stage.MARKED.get() == 0, "Shader-off retains unmarked native geometry");
            ready = true;
            if (photoReady) {
                var snapshot = snapshot(stage);snapshot.addProperty("epoch", epoch);snapshot.addProperty("shader", shader);
                snapshot.addProperty("levelIdentity", System.identityHashCode(mc.level));snapshot.addProperty("playerIdentity", System.identityHashCode(mc.player));
                snapshot.addProperty("screenshot", screenshot());snapshot.addProperty("resourceReload", epoch == 1 && sequence.size() > 1);
                epochs.add(snapshot);
                if (epoch + 1 == sequence.size()) finish(mc, null);
                else {
                    shader = sequence.get(++epoch);currentStage = new Stage();wait = 0;frames = 0;
                    ready = false;photoReady = false;photoRequested = false;
                    selectShader();mc.levelRenderer.allChanged();
                    if (epoch == 1) resourceReload = mc.reloadResourcePacks();
                }
            }
        } catch (Throwable failure) { finish(mc, failure); }
    }
    private void frame(RenderFrameEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (!placed || finished || mc.level == null || mc.player == null || mc.screen != null || mc.getOverlay() != null) return;frames++;
        if (ready && !photoRequested) {
            photoRequested = true;
            Screenshot.grab(root.toFile(), screenshot(), mc.getMainRenderTarget(), message -> photoReady = true);
        }
    }
    private String screenshot() { return sequence.size() == 1 ? "grassrise-world.png" : "grassrise-world-" + epoch + ".png"; }
    private void selectShader() throws java.io.IOException {
        if (!shader.equals("off")) Iris.getIrisConfig().setShaderPackName(shader);
        Iris.getIrisConfig().setShadersEnabled(!shader.equals("off"));Iris.getIrisConfig().save();Iris.reload();
    }
    private void serverTick(ServerTickEvent.Post event) {
        if (placed || finished || event.getServer().getPlayerList().getPlayers().isEmpty()) return;
        try {
            var server = event.getServer();var level = server.overworld();
            check(level.getSeed() == 42, "Wrong scene seed");
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);level.setDayTime(6000);
            for (int x = 0; x <= 15; x++) for (int z = 0; z <= 19; z++) {
                level.setBlock(new BlockPos(x, 79, z), Blocks.STONE.defaultBlockState(), 3);
                level.setBlock(new BlockPos(x, 80, z), x >= 2 && x <= 13 && z >= 2 && z <= 13 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.STONE.defaultBlockState(), 3);
            }
            var player = server.getPlayerList().getPlayers().getFirst();
            player.setGameMode(uniformHands ? GameType.CREATIVE : GameType.SPECTATOR);
            if (uniformHands) {
                player.getAbilities().flying = true;player.onUpdateAbilities();
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE));
                player.getInventory().setChanged();player.containerMenu.broadcastChanges();
            }
            player.teleportTo(8.5, 83, 18.5);player.connection.teleport(8.5, 83, 18.5, 180, 25);placed = true;
        } catch (Throwable failure) { serverFailure = failure; }
    }
    private void finish(Minecraft mc, Throwable failure) {
        if (finished) return;finished = true;
        if (Boolean.getBoolean("skyweave_compat.probe.rendererUniforms")) ClientRendererUniformProbe.flush();
        if (Boolean.getBoolean("skyweave_compat.probe.veilFramebuffer")) ClientVeilFramebufferProbe.flush();
        report.addProperty("passed", failure == null);if (failure != null) { failure.printStackTrace();report.addProperty("error", failure.toString()); }
        snapshot(currentStage).entrySet().forEach(entry -> report.add(entry.getKey(), entry.getValue()));
        report.add("epochs", epochs);
        var errors = new JsonArray();ERRORS.forEach(errors::add);report.add("observerErrors", errors);
        report.addProperty("shaderActive", Iris.isPackInUseQuick());report.addProperty("shader", Iris.getCurrentPackName());
        try {
            var versions = new TreeMap<String, String>();
            for (var mod : net.neoforged.fml.ModList.get().getMods()) versions.put(mod.getModId(), mod.getVersion().toString());
            report.add("loadedVersions", new Gson().toJsonTree(versions));
            report.addProperty("activeBackend", design.inherent.skyweavecompat.OptionalIntegrations.enabled(
                    design.inherent.skyweavecompat.Feature.GRASSRISE_SODIUM_BACKEND));
            report.addProperty("nativeBackend", Class.forName("dev.grassrise.neoforge.Integration").getMethod("mode").invoke(null).toString());
            if (net.neoforged.fml.ModList.get().isLoaded("veil")) report.addProperty("veilClassOrigin", Class.forName(
                    "foundry.veil.impl.client.render.shader.program.ShaderProgramImpl", false, getClass().getClassLoader())
                    .getProtectionDomain().getCodeSource().getLocation().toExternalForm());
            if (net.neoforged.fml.ModList.get().isLoaded("dynamic_fps")) {
                var config = Class.forName("dynamic_fps.impl.config.DynamicFPSConfig");
                boolean enabled = (Boolean) config.getMethod("enabled").invoke(config.getField("INSTANCE").get(null));
                boolean disabled = (Boolean) Class.forName("dynamic_fps.impl.DynamicFPSMod").getMethod("isDisabled").invoke(null);
                report.addProperty("dynamicFpsEnabled", enabled);report.addProperty("dynamicFpsDisabled", disabled);
                check(!enabled && disabled, "Native Dynamic FPS baseline must be disabled");
            }
        } catch (Throwable problem) { problem.printStackTrace();report.addProperty("passed", false);report.addProperty("profileError", problem.toString()); }
        report.addProperty("scope", "Original chunk compiler and Grassrise emitter/override observations with native rendered grass scene; no moving-body, whole-pack or performance acceptance");
        try { Files.writeString(root.resolve("grassrise-world-proof.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report)); }
        catch (Exception problem) { throw new IllegalStateException(problem); }
        mc.stop();
    }
    private JsonObject snapshot(Stage stage) {
        var row = new JsonObject();row.addProperty("nativeQuads", stage.QUADS.get());row.addProperty("bladeQuads", stage.BLADES.get());
        row.addProperty("approvedBladeQuads", stage.APPROVED.get());row.addProperty("markedBladeQuads", stage.MARKED.get());
        row.addProperty("markedBaseQuads", stage.BASE_MARKED.get());row.addProperty("renderFrames", frames);
        var samples = new JsonArray();stage.SAMPLES.forEach(samples::add);row.add("samples", samples);
        var packs = new JsonArray();Minecraft.getInstance().getResourcePackRepository().getSelectedIds().forEach(packs::add);
        row.add("selectedPacks", packs);return row;
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
