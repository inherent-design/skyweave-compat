package design.inherent.skyweavecompat.climate;

import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.FeatureSelection;
import design.inherent.skyweavecompat.SkyweaveCompat;
import design.inherent.skyweavecompat.terrain.RegionalWorld;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.InterModComms;
import net.neoforged.fml.event.lifecycle.InterModEnqueueEvent;
import net.neoforged.fml.event.lifecycle.InterModProcessEvent;

/** The generator owns climate snapshots. Only native temperature calls see the projected coordinate. */
public final class RegionalWeather {
    private static volatile BiFunction<LevelReader,Supplier<?>,Object> weather;
    private static volatile java.util.function.DoubleSupplier sky;
    private static volatile Supplier<Vec3> atmosphere;
    private static volatile Predicate<Level> clientThread = level -> false;

    private RegionalWeather() {}

    public static void register(IEventBus bus, FeatureSelection selection) {
        if (selection.enabled(Feature.SABLE_CLIMATE))
            bus.addListener((InterModEnqueueEvent event) ->
                    InterModComms.sendTo("skyweave", "skyweave_compat:parent_temperature_v1",
                            () -> (BiFunction<Level,BlockPos,BlockPos>) RegionalWeather::project));
        if (selection.enabled(Feature.ISLAND_SHADER_ENVIRONMENT) || selection.enabled(Feature.DH_GENERIC_RENDERING)
                || selection.enabled(Feature.SNOW_REAL_MAGIC_CLIMATE)
                || selection.enabled(Feature.SNOW_UNDER_TREES_CLIMATE))
            bus.addListener(RegionalWeather::receive);
    }

    @SuppressWarnings("unchecked")
    private static void receive(InterModProcessEvent event) {
        InterModComms.getMessages(SkyweaveCompat.ID, "skyweave:air_v1"::equals)
                .filter(message -> message.senderModId().equals("skyweave"))
                .forEach(message -> {
                    if (atmosphere != null || !(message.messageSupplier().get() instanceof Supplier<?> provider))
                        throw new IllegalStateException("Expected one Skyweave air provider");
                    atmosphere = (Supplier<Vec3>) provider;
                });
        InterModComms.getMessages(SkyweaveCompat.ID, "skyweave:deep_dark_sky_v1"::equals)
                .filter(message -> message.senderModId().equals("skyweave"))
                .forEach(message -> {
                    if (sky != null || !(message.messageSupplier().get() instanceof java.util.function.DoubleSupplier weight))
                        throw new IllegalStateException("Expected one Skyweave appearance provider");
                    sky = weight;
                });
        InterModComms.getMessages(SkyweaveCompat.ID, "skyweave:weather_v1"::equals)
                .filter(message -> message.senderModId().equals("skyweave"))
                .forEach(message -> {
                    if (weather != null || !(message.messageSupplier().get() instanceof BiFunction<?,?,?> query))
                        throw new IllegalStateException("Expected one Skyweave weather provider");
                    weather = (BiFunction<LevelReader,Supplier<?>,Object>) query;
                });
    }

    /** Density shift, vertical separation, and local mist. No binding leaves stock optics intact. */
    public static Vec3 air() {
        var provider = atmosphere;
        return provider == null ? Vec3.ZERO : provider.get();
    }

    public static float deepDarkSky() {
        var provider = sky;
        return provider == null ? 0 : (float) provider.getAsDouble();
    }

    public static void clientThread(Predicate<Level> check) {
        clientThread = check;
    }

    private static BlockPos project(Level level, BlockPos pos) {
        if (!RegionalWorld.matches(level)) return pos;
        // Sable's mutable plot index belongs to the level thread. A generation worker uses its own snapshot.
        if (level instanceof ServerLevel server ? !server.getServer().isSameThread() : !clientThread.test(level))
            return pos;
        return SableTemperature.parent(level, pos);
    }

    @SuppressWarnings("unchecked")
    public static <T> T query(LevelReader reader, Supplier<T> operation) {
        var provider = weather;
        // Even a foreign level needs a fresh scope to mask an enclosing island query.
        // Skyweave returns the operation's original value and owns the generator check.
        return provider != null ? (T) provider.apply(reader, operation) : operation.get();
    }
}
