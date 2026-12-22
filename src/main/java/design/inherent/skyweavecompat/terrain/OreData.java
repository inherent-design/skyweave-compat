package design.inherent.skyweavecompat.terrain;

import java.io.IOException;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/** Validate live reloads without replacing the world-bound plan. */
final class OreData extends SimplePreparableReloadListener<OreRules> {
    static void register(AddReloadListenerEvent event) { event.addListener(new OreData()); }

    private static Map<String,String> files(ResourceManager resources, String folder) {
        String directory = "skyweave/" + folder;
        var files = resources.listResources(directory, key -> key.getPath().endsWith(".json"));
        if (files.size() > 512) throw new IllegalArgumentException("Too many " + directory + " files");
        var result = new TreeMap<String,String>();
        for (var entry : files.entrySet()) {
            var key = entry.getKey();
            String path = key.getPath();
            try (var reader = entry.getValue().openAsReader()) {
                var text = new char[8193];
                int size = 0;
                while (size < text.length) {
                    int count = reader.read(text,size,text.length-size);
                    if (count < 0) break;
                    size += count;
                }
                if (size == text.length) throw new IOException("Exceeds 8192 characters");
                result.put(key.getNamespace() + ":" + path.substring(directory.length()+1,path.length()-5),
                        new String(text,0,size));
            } catch (IOException e) {
                throw new IllegalStateException("Cannot read ore data " + key,e);
            }
        }
        return result;
    }

    static OreRules read(ResourceManager resources) {
        return OreRules.parse(files(resources,"ore_policy"),files(resources,"ore_profiles"),files(resources,"ore_rules"));
    }

    @Override protected OreRules prepare(ResourceManager resources, ProfilerFiller profiler) {
        return read(resources);
    }

    @Override protected void apply(OreRules next, ResourceManager resources, ProfilerFiller profiler) {
        // Only server opening binds a plan. Reload validation cannot publish generation changes.
    }
}
