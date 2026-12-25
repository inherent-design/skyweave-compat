/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.prison;

import com.mojang.serialization.JsonOps;
import design.inherent.skyweavecompat.terrain.IslandAccess;
import design.inherent.skyweaveprison.PrisonContent;
import design.inherent.skyweaveprison.world.CourtNetwork;
import design.inherent.skyweaveprison.world.CourtPolicy;
import design.inherent.skyweaveprison.world.MainIslands;
import design.inherent.skyweaveprison.world.SpatialPrisonGenerator;
import net.minecraft.server.MinecraftServer;

/**
 * Inspect one live regional court network. Capture on the server thread, then request
 * districts on one serial worker. No request enters the generator's gameplay cache.
 */
public final class PrisonPreview implements AutoCloseable {
    private static final int CONSTRUCTION = 17;
    private static final class Binding {
        final long seed;
        final int offset;
        final CourtPolicy policy;
        final MainIslands islands;
        final IslandAccess access;
        final CourtNetwork network;
        private Thread owner;

        Binding(SpatialPrisonGenerator generator, IslandAccess access) {
            this.access = access;
            islands = generator.islands();
            seed = generator.courtSeed();
            offset = generator.profile.verticalOffset();
            policy = generator.profile.construction().orElseThrow();
            if (policy.version() != CONSTRUCTION) throw new IllegalStateException("Expected Prison construction 17");
            network = new CourtNetwork(seed, policy, islands);
        }

        synchronized void claim() {
            if (owner == null) owner = Thread.currentThread();
            if (owner != Thread.currentThread()) throw new IllegalStateException("Prison preview left its worker");
        }
    }

    private volatile Binding binding;

    PrisonPreview(SpatialPrisonGenerator generator, IslandAccess access) {
        binding = new Binding(generator, access);
    }

    public static PrisonPreview open(MinecraftServer server) {
        if (!server.isSameThread()) throw new IllegalStateException("Open Prison preview on the server thread");
        var level = server.getLevel(PrisonContent.DIMENSION);
        if (level == null || !(level.getChunkSource().getGenerator() instanceof SpatialPrisonGenerator generator)
                || generator.layoutRevision != 3 || generator.islands() == null
                || !(generator.islands().source() instanceof RegionalPrison regional)
                || generator.islands().surface() != regional)
            throw new IllegalStateException("Expected a bound regional Prison network");
        return regional.preview(generator, IslandAccess.open(server.overworld()));
    }

    private Binding active() {
        var current = binding;
        if (current == null || !current.access.active()) throw new IllegalStateException("Prison preview expired");
        return current;
    }

    /** Effective seed for metadata. Do not apply the salt a second time. */
    public long seed() { return active().seed; }
    public int offset() { return active().offset; }
    public CourtPolicy policy() { return active().policy; }

    public CourtNetwork.District plan(int districtX, int districtZ) {
        return plan(districtX, districtZ, policy());
    }

    /** Apply a codec-validated C17 policy to this call only. Coordinates are signed 256-block districts. */
    public CourtNetwork.District plan(int districtX, int districtZ, CourtPolicy tuned) {
        var current = active();
        current.claim();
        var network = current.network;
        if (tuned != current.policy) {
            if (tuned.version() != CONSTRUCTION) throw new IllegalArgumentException("Expected Prison construction 17");
            var encoded = CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE, tuned).getOrThrow(IllegalArgumentException::new);
            var decoded = CourtPolicy.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow(IllegalArgumentException::new);
            network = new CourtNetwork(current.seed, decoded, current.islands);
        }
        var result = network.plan(districtX, districtZ);
        active();
        return result;
    }

    @Override public void close() { binding = null; }
}
