package design.inherent.skyweavecompat.terrain;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.neoforged.fml.ModList;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Capture validated common switches after load. No live setting or foreign instance crosses this boundary. */
public final class ResourceProviders {
    private ResourceProviders() {}

    static Map<String,Boolean> disabled() {
        var flags = new TreeMap<String,Boolean>();
        providerSwitch(flags, "create", "disableWorldGen");
        providerSwitch(flags, "createpropulsion", "disableWorldgen");
        return Map.copyOf(flags);
    }

    public static Map<String,Map<String,Object>> capture() {
        return roots(disabled());
    }

    static Map<String,Map<String,Object>> roots(Map<String,Boolean> flags) {
        var roots = new TreeMap<String,Map<String,Object>>();
        if (flags.containsKey("create"))
            roots.put("create:zinc_ore", Map.of("version", "6.0.10", "disabled", flags.get("create"),
                    "filter", "create:config_filter", "class", "com.simibubi.create.infrastructure.worldgen.ConfigPlacementFilter",
                    "guide", ""));
        if (flags.containsKey("createpropulsion")) {
            for (var suffix : List.of("", "_buried", "_large", "_medium"))
                roots.put("createpropulsion:ore_platinum" + suffix, Map.of("version", "2.1",
                        "disabled", flags.get("createpropulsion"), "filter", "", "class", "",
                        "guide", suffix.isEmpty() ? "platinum" : ""));
        }
        return Map.copyOf(roots);
    }

    private static void providerSwitch(Map<String,Boolean> disabled,String mod,String property) {
        if (!ModList.get().isLoaded(mod)) return;
        String file = mod + "-common.toml";
        var config = ModConfigs.getConfigSet(ModConfig.Type.COMMON).stream()
                .filter(c -> c.getModId().equals(mod) && c.getFileName().equals(file)).findFirst().orElse(null);
        if (config == null || config.getLoadedConfig() == null || !(config.getSpec() instanceof ModConfigSpec spec)
                || !(spec.getValues().get(List.of("worldgen",property)) instanceof ModConfigSpec.ConfigValue<?> value)
                || !(value.get() instanceof Boolean flag))
            throw new IllegalStateException("Review the registered worldgen switch in " + file + ": " + property);
        disabled.put(mod,flag);
    }
}
