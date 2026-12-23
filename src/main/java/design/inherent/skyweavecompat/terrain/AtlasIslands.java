package design.inherent.skyweavecompat.terrain;

import design.inherent.skyweavecompat.AtlasExport;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;
import org.sathrek.sky_archipelago.worldgen.generator.field.model.IslandDescriptor;
import net.minecraft.server.level.ServerLevel;
import org.sathrek.sky_archipelago.worldgen.generator.core.SkyIslandChunkGenerator;

/** This optional provider is resolved only for the admitted Sky Archipelago cohort. */
public final class AtlasIslands {
    private AtlasIslands() {}

    public static AtlasExport.Terrain open(ServerLevel level, Map<String,Object> data) {
        var chunks = level.getChunkSource();
        if (!(chunks.getGenerator() instanceof SkyIslandChunkGenerator generator)
                || !((GeologicalGenerator)(Object)generator).skyweave$isEnabled()) return null;
        var field = ((GeologicalGenerator)(Object)generator).skyweave$field(chunks.randomState());
        var settings = generator.resolvedSkyIslandSettings();
        var profile = ((ProfiledTerrain)(Object)field).skyweave$profile();
        var clusters = (ClusterField)(Object)field;
        var interiors = (InteriorField)(Object)field;
        return sampler(data,profile,(x,z) -> interiors.skyweave$contextAt(x,z,settings),
                island -> clusters.skyweave$owner(island,settings));
    }

    static AtlasExport.Terrain sampler(Map<String,Object> data, GenerationProfile profile,
            BiFunction<Integer,Integer,IslandContext> context, Function<IslandDescriptor,ClusterLayout.Cell> owner) {
        var islands = new TreeMap<String,Object>();
        data.put("profile",profile);
        data.put("islands",islands);
        data.put("shapeProfile",ShapeConfiguration.profile());
        var owners = new HashMap<IslandDescriptor,ClusterLayout.Cell>();
        return (x,z,point) -> {
            var column = context.apply(x,z);
            var spans = new ArrayList<Object>();
            Integer top = null;
            for (var body : column.bodies()) {
                var island = body.island();
                var cell = owners.computeIfAbsent(island,owner);
                String key = cell.x()+","+cell.z()+":"+Long.toUnsignedString(island.seed());
                islands.computeIfAbsent(key,ignored -> {
                    var record = new TreeMap<String,Object>();
                    record.put("cell",List.of(cell.x(),cell.z()));
                    record.put("x",island.centerX());
                    record.put("y",island.centerY());
                    record.put("z",island.centerZ());
                    record.put("rx",island.radiusX());
                    record.put("rz",island.radiusZ());
                    record.put("rotation",island.rotation());
                    record.put("family",island.family().name());
                    record.put("shape",island.archetype().name());
                    record.put("erosion",island.erosionStrength());
                    record.put("cliffDepth",island.cliffDepth());
                    record.put("hang",List.of(island.hangOffsetX(),island.hangDepth(),island.hangOffsetZ()));
                    record.put("tail",List.of(island.tailRadiusX(),island.tailRadiusZ()));
                    record.put("plateauHeight",island.plateauHeight());
                    record.put("plateau",body.geology().surface());
                    record.put("bottom",body.geology().bottom());
                    return record;
                });
                int high = body.exterior().topY();
                spans.add(List.of(key,body.exterior().bottomY(),high,body.fringe(),body.climateDatum()));
                if (top==null || high>top) top=high;
            }
            point.put("spans",spans);
            return top;
        };
    }
}
