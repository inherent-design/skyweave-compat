package design.inherent.skyweavecompat.wayfinder;

import design.inherent.skyweavecompat.SkyweaveCommands;
import design.inherent.skyweavecompat.configuration.*;
import design.inherent.skyweavecompat.terrain.IslandAccess;
import design.inherent.skyweavecompat.terrain.RegionalWorld;
import design.inherent.wayfinder.TravelPolicy;
import design.inherent.wayfinder.TravelSurvey;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import java.util.function.IntPredicate;
import design.inherent.wayfinder.Wayfinder;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/** Compat owns the editable policy. Every admitted request takes an immutable copy. */
public final class WayfinderPolicies {
    private static final Map<MinecraftServer, SettingsPolicy<WayfinderSettings>> SERVERS = new IdentityHashMap<>();

    private WayfinderPolicies() {}

    private static TravelPolicy snapshot(WayfinderSettings settings) {
        return new TravelPolicy(settings.cooldownTicks(), settings.placementLookupHeight(), settings.stepsPerTick(),
                settings.concurrentRequests(), settings.requestTimeoutTicks(), settings.blockedBlocks());
    }

    private static TravelSurvey survey(ServerLevel level) {
        if (!RegionalWorld.owns(level) || !RegionalWorld.matches(level)) return null;
        var access = IslandAccess.open(level);
        return new TravelSurvey() {
            public boolean active() { return access.active(); }
            public IntPredicate column(int x, int y, int z) {
                var layers = access.column(new BlockPos(x, y, z));
                return height -> {
                    for (var layer : layers) if (layer.run().contains(height)) return true;
                    return false;
                };
            }
        };
    }

    public static void register(IEventBus bus) {
        Wayfinder.register(bus, server -> {
            var initial = WayfinderSettings.load(ConfigLocations.ownedDirectory(FMLPaths.CONFIGDIR.get()));
            var policy = new SettingsPolicy<>(initial, () -> SettingsReload.requireThread(server));
            SERVERS.put(server, policy);
            return () -> snapshot(policy.current());
        }, event -> SkyweaveCommands.free(event, "wayfinder"), source -> SkyweaveCommands.help(source, "wayfinder"), true, WayfinderPolicies::survey);
        SettingsReload.registerPolicy("wayfinder", WayfinderSettings.FILE, PolicyDefinitions.WAYFINDER, SERVERS::get);
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            var policy = SERVERS.remove(event.getServer());
            if (policy != null) policy.close();
        });
    }

    public static SettingsPolicy.Snapshot<WayfinderSettings> readPolicy(net.minecraft.commands.CommandSourceStack source) {
        SettingsReload.requireThread(source.getServer());
        var state = SERVERS.get(source.getServer());
        if (state == null) throw new IllegalStateException("Wayfinder is unavailable in this server context");
        return state.read(() -> source.hasPermission(3));
    }
    public static SettingsPolicy.Snapshot<WayfinderSettings> applyPolicy(net.minecraft.commands.CommandSourceStack source,
            SettingsPolicy.Revision expected, WayfinderSettings candidate) {
        SettingsReload.requireThread(source.getServer());
        var state = SERVERS.get(source.getServer());
        if (state == null) throw new IllegalStateException("Wayfinder is unavailable in this server context");
        return state.prepare(expected,candidate,() -> source.hasPermission(3)).apply(() -> source.hasPermission(3));
    }
}
