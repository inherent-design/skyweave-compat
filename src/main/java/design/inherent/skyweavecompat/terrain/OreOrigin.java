package design.inherent.skyweavecompat.terrain;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import org.sathrek.sky_archipelago.config.SkyIslandSettings;

/** A geometry miss can move a slot before its terminal biome filter. Never retry native writes. */
public final class OreOrigin {
    private OreOrigin() {}

    public static BlockPos select(PlacementContext placement, InteriorField field, SkyIslandSettings settings,
            GeologicalFrame frame, OreRoster.Entry entry, BlockPos origin, int slot) {
        var band = entry.band();
        var column = field.skyweave$contextAt(origin.getX(),origin.getZ(),settings);
        var owner = contributor(column,frame);
        if (owner == null) {
            entry.observe(OreRoster.Outcome.NO_BODY);
            return null;
        }
        if (suitable(column,owner,band,origin.getY())) {
            boolean rock = rock(entry,placement,origin);
            entry.observe(rock ? OreRoster.Outcome.ORIGINAL : OreRoster.Outcome.NO_ROCK);
            return rock ? origin : null;
        }
        if (band.alternatives() == 0) {
            entry.observe(OreRoster.Outcome.MISSED);
            return null;
        }
        var world = placement.getLevel();
        if (!placement.generator().getBiomeGenerationSettings(world.getBiome(origin))
                .hasFeature(placement.topFeature().orElseThrow())) {
            entry.observe(OreRoster.Outcome.INELIGIBLE);
            return null;
        }
        long key = world.getSeed() ^ origin.asLong() ^ ((long)entry.id().hashCode() << 32)
                ^ world.getLevel().dimension().location().hashCode() ^ (slot * 0x9e3779b97f4a7c15L);
        for (int i = 0; i < band.alternatives(); i++) {
            int offset = offset(key,band.radius(),i);
            int x = origin.getX() + (short)(offset >> 16);
            int z = origin.getZ() + (short)offset;
            if ((x >> 4) != (origin.getX() >> 4) || (z >> 4) != (origin.getZ() >> 4)) continue;
            var other = field.skyweave$contextAt(x,z,settings);
            var body = contributor(other,frame);
            if (body == null || !body.island().equals(owner.island()) || !suitable(other,body,band,origin.getY())) continue;
            var candidate = new BlockPos(x,origin.getY(),z);
            if (rock(entry,placement,candidate)) {
                entry.observe(OreRoster.Outcome.ALTERNATIVE);
                return candidate;
            }
        }
        entry.observe(OreRoster.Outcome.MISSED);
        return null;
    }

    // Rotate through eight distinct directions. Radius is Euclidean, including diagonal offsets.
    static int offset(long key, int radius, int index) {
        long mixed = new java.util.SplittableRandom(key).nextLong();
        int direction = ((int)mixed + 3 * index) & 7;
        int dx = Integer.compare(2, Math.min(direction,8-direction));
        int dz = Integer.compare(2, Math.abs(direction-2));
        int limit = dx != 0 && dz != 0 ? (int)Math.sqrt(radius * radius / 2) : radius;
        if (radius == 1) {
            int cardinal = ((int)mixed + index) & 3;
            dx = cardinal == 0 ? 1 : cardinal == 2 ? -1 : 0;
            dz = cardinal == 1 ? 1 : cardinal == 3 ? -1 : 0;
            limit = 1;
        }
        int length = 1 + (int)((mixed >>> (8 + index * 8)) & 255) % limit;
        return (dx * length << 16) | (dz * length & 65535);
    }

    private static IslandContext.Body contributor(IslandContext column, GeologicalFrame frame) {
        IslandContext.Body owner = null;
        for (var body : column.bodies()) {
            if (!body.geology().equals(frame) || body.fringe()) continue;
            if (owner != null) return null;
            owner = body;
        }
        return owner;
    }

    private static boolean suitable(IslandContext column, IslandContext.Body body, OreBand band, int y) {
        if (!band.covered(body.exterior().bottomY(), body.exterior().topY(),y)) return false;
        for (var other : column.bodies()) if (other != body && other.contains(y)) return false;
        var occupancy = column.naturalAt(body,y);
        if (occupancy == IslandContext.Occupancy.UNKNOWN)
            throw new IllegalStateException("Missing natural ore column for " + body.island());
        return occupancy == IslandContext.Occupancy.SOLID;
    }

    // Sample the immutable base column, never a neighbor chunk or the mutable decoration surface.
    private static boolean rock(OreRoster.Entry entry, PlacementContext placement, BlockPos pos) {
        var level = placement.getLevel();
        var state = placement.generator().getBaseColumn(pos.getX(),pos.getZ(),level,
                level.getLevel().getChunkSource().randomState()).getBlock(pos.getY());
        return entry.accepts(state);
    }
}
