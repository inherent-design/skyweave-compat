package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.FluidState;

/** Bounded observation of actual chunk compiler output for two fresh fixture pools. */
public final class ClientSodiumFluidProbe {
    private record Source(String fluid, BlockPos position) {}
    private static final ThreadLocal<Source> SOURCE = new ThreadLocal<>();
    private static final ConcurrentHashMap<String, AtomicLong> COUNTS = new ConcurrentHashMap<>();
    private static final ConcurrentLinkedQueue<JsonObject> SAMPLES = new ConcurrentLinkedQueue<>();
    private static final ConcurrentLinkedQueue<String> ERRORS = new ConcurrentLinkedQueue<>();
    private static volatile boolean seeded;
    private static long rebuild;

    public static void begin(FluidState fluid, BlockPos position) {
        SOURCE.set(new Source(BuiltInRegistries.FLUID.getKey(fluid.getType()).toString(), position.immutable()));
    }
    public static void end() { SOURCE.remove(); }

    public static void quad(Object renderer, Object quad) {
        var source = SOURCE.get();
        if (source == null || source.position().getY() != 80 || source.position().getZ() < 1 || source.position().getZ() > 6
                || !((source.position().getX() >= 1 && source.position().getX() <= 6)
                    || (source.position().getX() >= 13 && source.position().getX() <= 18))) return;
        if (!source.fluid().equals("minecraft:water") && !source.fluid().equals("minecraft:lava")) return;
        long count = COUNTS.computeIfAbsent(source.fluid(), ignored -> new AtomicLong()).incrementAndGet();
        if (count > 12) return;
        try {
            var quadType = Class.forName("net.caffeinemc.mods.sodium.client.model.quad.ModelQuadView");
            int expected = (int) quadType.getMethod("sodium$getFaceNormal").invoke(quad);
            var field = renderer.getClass().getDeclaredField("vertices"); field.setAccessible(true);
            var vertices = (Object[]) field.get(renderer);
            var row = new JsonObject(); row.addProperty("fluid", source.fluid());
            row.addProperty("worldPosition", source.position().toShortString());
            row.addProperty("nativeFaceNormal", expected); row.addProperty("thread", Thread.currentThread().getName());
            var values = new JsonArray();
            for (Object vertex : vertices) {
                int actual = (int) vertex.getClass().getMethod("veil$getPackedNormal").invoke(vertex);
                values.add(actual);
                if (actual != expected) throw new AssertionError("Native fluid normal differs: " + actual + " != " + expected);
            }
            if (vertices.length != 4) throw new AssertionError("Native quad vertex count changed");
            row.add("nativeVertexNormals", values); SAMPLES.add(row);
        } catch (ReflectiveOperationException | AssertionError failure) {
            if (ERRORS.size() < 8) ERRORS.add(failure.toString());
        }
    }

    public static void seed() throws Exception {
        var mc = Minecraft.getInstance();
        var root = mc.gameDirectory.toPath();
        if (!Boolean.getBoolean("skyweave_compat.probe.sodiumFluidMesh") || !Files.isRegularFile(root.resolve("sodium-qualification.json"))
                || mc.getSingleplayerServer() == null || mc.player == null || seeded)
            throw new IllegalStateException("Expected a fresh connected owned fluid fixture");
        var server = mc.getSingleplayerServer(); var uuid = mc.player.getUUID();
        server.submit(() -> {
            var level = server.overworld(); var player = server.getPlayerList().getPlayer(uuid);
            for (int offset : new int[]{0, 12}) {
                for (int x = 0; x <= 7; x++) for (int z = 0; z <= 7; z++) {
                    level.setBlockAndUpdate(new BlockPos(offset + x, 79, z), Blocks.STONE.defaultBlockState());
                    boolean edge = x == 0 || x == 7 || z == 0 || z == 7;
                    level.setBlockAndUpdate(new BlockPos(offset + x, 80, z), edge ? Blocks.STONE.defaultBlockState()
                            : (offset == 0 ? Blocks.WATER : Blocks.LAVA).defaultBlockState());
                }
            }
            for (int x = 7; x <= 12; x++) for (int z = 13; z <= 17; z++)
                level.setBlockAndUpdate(new BlockPos(x, 83, z), Blocks.STONE.defaultBlockState());
            player.teleportTo(9.5, 84, 16.5); player.setYRot(180); player.setXRot(30);
            player.connection.teleport(9.5, 84, 16.5, 180, 30);
        }).get();
        mc.options.pauseOnLostFocus = false; mc.setScreen(null); seeded = true;
    }

    public static JsonObject snapshot() {
        var mc = Minecraft.getInstance(); var result = new JsonObject(); result.addProperty("seeded", seeded);
        result.addProperty("requestedRebuild", rebuild);
        if (net.neoforged.fml.ModList.get().isLoaded("iris")) {
            result.addProperty("shaderActive", net.irisshaders.iris.Iris.isPackInUseQuick());
            result.addProperty("loadedShader", net.irisshaders.iris.Iris.getCurrentPackName());
            var pipeline = net.irisshaders.iris.Iris.getPipelineManager().getPipelineNullable();
            result.addProperty("pipeline", pipeline == null ? "none" : pipeline.getClass().getName());
            result.addProperty("shaderError", net.irisshaders.iris.Iris.getStoredError().map(Object::toString).orElse(""));
        }
        var counts = new JsonObject(); COUNTS.forEach((key, value) -> counts.addProperty(key, value.get())); result.add("nativeQuadCounts", counts);
        var samples = new JsonArray(); SAMPLES.forEach(samples::add); result.add("nativeMesherSamples", samples);
        var errors = new JsonArray(); ERRORS.forEach(errors::add); result.add("errors", errors);
        result.addProperty("worldLoaded", mc.level != null && mc.player != null);
        if (mc.level != null) {
            try {
                var renderer = Class.forName("net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer");
                result.addProperty("terrainComplete", (boolean) renderer.getMethod("isTerrainRenderComplete")
                        .invoke(renderer.getMethod("instance").invoke(null)));
            } catch (ReflectiveOperationException failure) { throw new IllegalStateException("Native mesh completion API changed", failure); }
        }
        result.addProperty("paused", mc.isPaused()); result.addProperty("screen", mc.screen == null ? "none" : mc.screen.getClass().getName());
        boolean water = SAMPLES.stream().anyMatch(row -> row.get("fluid").getAsString().equals("minecraft:water") && row.get("nativeFaceNormal").getAsInt() != 0);
        boolean lava = SAMPLES.stream().anyMatch(row -> row.get("fluid").getAsString().equals("minecraft:lava") && row.get("nativeFaceNormal").getAsInt() != 0);
        result.addProperty("passed", seeded && water && lava && ERRORS.isEmpty());
        result.addProperty("scope", "Actual Sodium chunk compiler fluid quads and Veil native vertex normals in fresh owned pools; no shader-family or complete pack acceptance");
        return result;
    }
    public static void rebuild() {
        if (!Boolean.getBoolean("skyweave_compat.probe.sodiumFluidMesh") || !seeded || Minecraft.getInstance().level == null)
            throw new IllegalStateException("Expected connected owned fluid scene");
        COUNTS.clear(); SAMPLES.clear(); ERRORS.clear(); rebuild++;
        Minecraft.getInstance().levelRenderer.allChanged();
    }
    private ClientSodiumFluidProbe() {}
}
