package design.inherent.skyweavecompat.terrain;

import design.inherent.skyweavecompat.AtlasExport;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;

/** The regional format keeps each natural interval, including water and gaps between stacked bodies. */
public final class RegionalAtlas implements AtlasExport.Terrain {
    private static final int MAX_RUNS = 131_072;
    private final IslandAccess islands;
    private final int sampleY;
    private final Map<String,Object> members = new TreeMap<>();
    private int remaining = MAX_RUNS;

    public RegionalAtlas(IslandAccess islands, int sampleY, Map<String,Object> data) {
        this.islands = islands;
        this.sampleY = sampleY;
        data.put("format", "island-atlas/2");
        data.put("stage", "natural");
        data.put("members", members);
    }

    @Override public Integer sample(int x, int z, Map<String,Object> point) {
        var layers = islands.column(new BlockPos(x, sampleY, z));
        remaining -= layers.size();
        if (remaining < 0) throw new IllegalStateException("Island atlas exceeds the natural interval limit");
        var runs = new ArrayList<List<?>>(layers.size());
        Integer top = null;
        for (var layer : layers) {
            var run = layer.run();
            String id = run.id().key();
            members.computeIfAbsent(id, ignored -> {
                var c = layer.center();
                return Map.of("center", List.of(c.getX(), c.getY(), c.getZ()), "role", layer.role(),
                        "profile", layer.profile(), "fringe", run.fringe(), "depth", layer.depth());
            });
            runs.add(List.of(id, run.min(), run.end(), run.material(), layer.reference()));
            top = run.end() - 1;
        }
        point.put("runs", runs);
        return top;
    }
}
