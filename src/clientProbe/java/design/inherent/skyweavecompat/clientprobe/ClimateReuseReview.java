package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.terrain.CaveProjection;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.RandomState;
import org.sathrek.sky_archipelago.worldgen.generator.core.SkyIslandChunkGenerator;

/** Compare actual queries with the exact released implementation, counting top-level sampling. */
final class ClimateReuseReview {
    static JsonObject compare(MinecraftServer server, Path control) throws Exception {
        if (!HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(control)))
                .equals("136991c256372190e9331c9983bca87c6bebe894f7203d334068570bd201cde2"))
            throw new IllegalStateException("Climate control must be the exact public Compat 0.53.0 JAR");
        var level = server.overworld();
        if (!(level.getChunkSource().getGenerator() instanceof SkyIslandChunkGenerator generator))
            throw new IllegalStateException("Climate equivalence requires the retained island generator");
        String target = CaveProjection.class.getName();
        try (var loader = new URLClassLoader(new java.net.URL[]{control.toUri().toURL()}, ClimateReuseReview.class.getClassLoader()) {
            @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!name.equals(target)) return super.loadClass(name, resolve);
                synchronized (getClassLoadingLock(name)) {
                    var loaded = findLoadedClass(name);
                    if (loaded == null) loaded = findClass(name);
                    if (resolve) resolveClass(loaded);
                    return loaded;
                }
            }
        }) {
            var original = Class.forName(target, true, loader).getMethod("relative", SkyIslandChunkGenerator.class,
                    RandomState.class, BiomeResolver.class, Holder.class, int.class, int.class, int.class, Climate.Sampler.class);
            var random = level.getChunkSource().randomState();
            var source = generator.projectedBiomeSource().climateSource();
            var position = server.getPlayerList().getPlayers().getFirst().blockPosition();
            var before = new AtomicInteger(); var after = new AtomicInteger();
            var oldSampler = counted(random.sampler(), before); var newSampler = counted(random.sampler(), after);
            int queries = 0, saved = 0;
            for (int x = -8; x <= 8; x += 4) for (int z = -8; z <= 8; z += 4)
                for (int y = level.getMinBuildHeight() / 4; y <= position.getY() / 4 + 8; y += 4) {
                    int qx = position.getX() / 4 + x, qz = position.getZ() / 4 + z;
                    var nativeBiome = source.getNoiseBiome(qx, y, qz, random.sampler());
                    before.set(0); after.set(0);
                    @SuppressWarnings("unchecked") var expected = (Holder<Biome>)original.invoke(null,
                            generator, random, source, nativeBiome, qx, y, qz, oldSampler);
                    var actual = CaveProjection.relative(generator, random, source, nativeBiome, qx, y, qz, newSampler);
                    if (!expected.equals(actual) || after.get() > before.get() || after.get() > 6)
                        throw new IllegalStateException("Climate query changed biome or repeated top-level sampling");
                    saved += (before.get() - after.get()) / 6; queries++;
                }
            if (saved == 0) throw new IllegalStateException("Climate control did not reach the changed fallback branch");
            var row = new JsonObject(); row.addProperty("equalNativeBiomeQueries", queries);
            row.addProperty("avoidedCompleteClimateSamples", saved);
            row.addProperty("scope", "Fixed queries around the test player against exact public 0.53.0; not a generation throughput benchmark");
            return row;
        }
    }

    private static Climate.Sampler counted(Climate.Sampler sampler, AtomicInteger counter) {
        return new Climate.Sampler(counted(sampler.temperature(), counter), counted(sampler.humidity(), counter),
                counted(sampler.continentalness(), counter), counted(sampler.erosion(), counter), counted(sampler.depth(), counter),
                counted(sampler.weirdness(), counter), sampler.spawnTarget());
    }

    private static DensityFunction counted(DensityFunction original, AtomicInteger counter) {
        return new DensityFunction.SimpleFunction() {
            @Override public double compute(FunctionContext context) { counter.incrementAndGet(); return original.compute(context); }
            @Override public double minValue() { return original.minValue(); }
            @Override public double maxValue() { return original.maxValue(); }
            @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { return original.codec(); }
        };
    }
}
