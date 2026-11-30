/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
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
    private record Source(BlockPos position, String model) {}
    private static final Source NONE = new Source(null, "");
    private static final ThreadLocal<ArrayDeque<Source>> SOURCES = ThreadLocal.withInitial(ArrayDeque::new);
    private static final AtomicLong QUADS = new AtomicLong(), BLADES = new AtomicLong(), APPROVED = new AtomicLong(), MARKED = new AtomicLong();
    private static final AtomicLong BASE_MARKED = new AtomicLong(), BLADE_SAMPLES = new AtomicLong(), BASE_SAMPLES = new AtomicLong();
    public record Capture(int expectedId, boolean blade, boolean marked, JsonObject row) {}
    private static final ConcurrentLinkedQueue<JsonObject> SAMPLES = new ConcurrentLinkedQueue<>();
    private static final ConcurrentLinkedQueue<String> ERRORS = new ConcurrentLinkedQueue<>();
    private final Path root = FMLPaths.GAMEDIR.get().toAbsolutePath().normalize();
    private final JsonObject report = new JsonObject();
    private final String shader;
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
            shader = input.get("shader").getAsString();
            check(shader.equals("off") || (!shader.contains("/") && !shader.contains("\\")
                    && Files.isRegularFile(root.resolve("shaderpacks").resolve(shader))), "Expected staged shader");
            report.add("input", input);
        } catch (Exception failure) { throw new IllegalStateException(failure); }
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener(this::serverTick);
        NeoForge.EVENT_BUS.addListener(this::frame);
    }

    public static void begin(BakedModel model, BlockState state, BlockPos position) {
        boolean patch = state.is(Blocks.GRASS_BLOCK) && position.getY() == 80 && position.getX() >= 2
                && position.getX() <= 13 && position.getZ() >= 2 && position.getZ() <= 13;
        SOURCES.get().push(patch ? new Source(position.immutable(), model.getClass().getName()) : NONE);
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
        long index = QUADS.incrementAndGet();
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
            if (blade) BLADES.incrementAndGet();if (approved && blade) APPROVED.incrementAndGet();
            JsonObject row = null;
            if ((blade ? BLADE_SAMPLES.getAndIncrement() < 48 : BASE_SAMPLES.getAndIncrement() < 8)) {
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
            return new Capture(expectedId, blade, marked, row);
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
            if (capture.marked()) { if (capture.blade()) MARKED.incrementAndGet();else BASE_MARKED.incrementAndGet(); }
            if (capture.row() != null) { capture.row().add("nativeVertexBlockIds", ids);SAMPLES.add(capture.row()); }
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
                mc.options.pauseOnLostFocus = false;mc.options.renderDistance().set(3);mc.options.simulationDistance().set(3);
                mc.options.hideGui = true;mc.options.bobView().set(false);
                if (!shader.equals("off")) Iris.getIrisConfig().setShaderPackName(shader);
                Iris.getIrisConfig().setShadersEnabled(!shader.equals("off"));Iris.getIrisConfig().save();Iris.reload();
                mc.createWorldOpenFlows().createFreshLevel("grassrise-native-world",
                        new LevelSettings("Native grass fixture", GameType.CREATIVE, false, Difficulty.PEACEFUL,
                                true, new GameRules(), WorldDataConfiguration.DEFAULT), new WorldOptions(42, false, false),
                        registries -> registries.registryOrThrow(Registries.WORLD_PRESET).get(ResourceLocation.withDefaultNamespace("flat")).createWorldDimensions(), mc.screen);
            }
            if (!placed || mc.player == null || mc.level == null || mc.getOverlay() != null) return;
            if (mc.screen != null) return;
            if (++wait < 60) return;
            if (Iris.getStoredError().isPresent()) throw new AssertionError("Native shader error: " + Iris.getStoredError().orElseThrow());
            boolean terrain = (boolean) Class.forName("net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer")
                    .getMethod("isTerrainRenderComplete").invoke(Class.forName("net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer").getMethod("instance").invoke(null));
            if (!ERRORS.isEmpty()) throw new AssertionError(ERRORS.toString());
            if (!terrain || BLADES.get() < 8 || frames < 10) return;
            check(Iris.isPackInUseQuick() == !shader.equals("off"), "Unexpected native shader owner");
            check(APPROVED.get() > 0 && SAMPLES.stream().anyMatch(row -> row.get("nativeGrassriseCall").getAsBoolean()), "Actual native approved blade emitter required");
            check(BASE_MARKED.get() == 0, "Ordinary base faces must not receive blade markers");
            if (!shader.equals("off")) check(MARKED.get() > 0, "Native shadow marker override required");
            else check(MARKED.get() == 0, "Shader-off retains unmarked native geometry");
            ready = true;
            if (photoReady) finish(mc, null);
        } catch (Throwable failure) { finish(mc, failure); }
    }
    private void frame(RenderFrameEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (!placed || finished || mc.level == null || mc.player == null || mc.screen != null || mc.getOverlay() != null) return;frames++;
        if (ready && !photoRequested) {
            photoRequested = true;
            Screenshot.grab(root.toFile(), "grassrise-world.png", mc.getMainRenderTarget(), message -> photoReady = true);
        }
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
            var player = server.getPlayerList().getPlayers().getFirst();player.setGameMode(GameType.SPECTATOR);
            player.teleportTo(8.5, 83, 18.5);player.connection.teleport(8.5, 83, 18.5, 180, 25);placed = true;
        } catch (Throwable failure) { serverFailure = failure; }
    }
    private void finish(Minecraft mc, Throwable failure) {
        if (finished) return;finished = true;
        report.addProperty("passed", failure == null);if (failure != null) { failure.printStackTrace();report.addProperty("error", failure.toString()); }
        report.addProperty("nativeQuads", QUADS.get());report.addProperty("bladeQuads", BLADES.get());
        report.addProperty("approvedBladeQuads", APPROVED.get());report.addProperty("markedBladeQuads", MARKED.get());report.addProperty("renderFrames", frames);
        report.addProperty("markedBaseQuads", BASE_MARKED.get());
        var samples = new JsonArray();SAMPLES.forEach(samples::add);report.add("samples", samples);
        var errors = new JsonArray();ERRORS.forEach(errors::add);report.add("observerErrors", errors);
        report.addProperty("shaderActive", Iris.isPackInUseQuick());report.addProperty("shader", Iris.getCurrentPackName());
        report.addProperty("scope", "Original chunk compiler and Grassrise emitter/override observations with native rendered grass scene; no moving-body, whole-pack or performance acceptance");
        try { Files.writeString(root.resolve("grassrise-world-proof.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report)); }
        catch (Exception problem) { throw new IllegalStateException(problem); }
        mc.stop();
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
