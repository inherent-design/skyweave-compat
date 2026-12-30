package design.inherent.skyweavecompat.probe;

import design.inherent.skyweavecompat.terrain.IslandAccess;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

/** Inspect installed grids on the level thread. No chunk request or generation. */
public final class RegionalSpreadProbe {
    private RegionalSpreadProbe() {}

    public static Map<String, Object> inspect(ServerLevel level) {
        var access = IslandAccess.open(level);
        var id = ResourceLocation.parse("skyvillages:skyvillage");
        var type = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolder(id).orElseThrow();
        var grids = level.getChunkSource().getGeneratorState().getPlacementsForStructure(type);
        if (grids.size() != 1 || !(grids.getFirst() instanceof RandomSpreadStructurePlacement grid))
            throw new AssertionError("Missing regional Sky Village spread");
        var other = new RandomSpreadStructurePlacement(grid.spacing(), grid.separation(), grid.spreadType(), 23734816) {};
        if (!access.ownsSpread(grid) || access.ownsSpread(other))
            throw new AssertionError("Survey misidentified the level's placement");
        int trials = 0;
        for (int dx = -8; dx <= 8; dx++) for (int dz = -8; dz <= 8; dz++) {
            int size = grid.spacing();
            int x = dx * size, z = dz * size;
            var start = grid.getPotentialStructureChunk(level.getSeed(), x, z);
            if (!start.equals(grid.getPotentialStructureChunk(level.getSeed(), x + size - 1, z + size - 1))
                    || Math.floorDiv(start.x, size) != dx || Math.floorDiv(start.z, size) != dz)
                throw new AssertionError("Inconsistent draw at " + x + ", " + z);
            trials++;
        }
        return Map.of("placement", grid.getClass().getName(), "signedDraws", trials,
                "family", access.families().getOrDefault(id.toString(), "standalone"));
    }
}
