/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModList;

/** Read-only runtime identities for the opt-in full-cohort replay fixtures. */
final class ClientFixtureProfile {
    private ClientFixtureProfile() { }

    static JsonObject capture() throws Exception {
        var versions = new TreeMap<String, String>();
        for (var mod : ModList.get().getMods()) versions.put(mod.getModId(), mod.getVersion().toString());
        var result = new JsonObject();var gson = new Gson();result.add("loadedVersions", gson.toJsonTree(versions));
        result.add("selectedPacks", gson.toJsonTree(Minecraft.getInstance().getResourcePackRepository().getSelectedIds()));
        result.add("activeAdaptations", gson.toJsonTree(design.inherent.skyweavecompat.OptionalIntegrations.selection()
                .active().stream().map(feature -> feature.key).sorted().toList()));
        if (versions.containsKey("dynamic_fps")) {
            requireVersion(versions, "dynamic_fps", "3.11.4");
            var config = Class.forName("dynamic_fps.impl.config.DynamicFPSConfig");
            boolean enabled = (Boolean) config.getMethod("enabled").invoke(config.getField("INSTANCE").get(null));
            boolean disabled = (Boolean) Class.forName("dynamic_fps.impl.DynamicFPSMod").getMethod("isDisabled").invoke(null);
            result.addProperty("dynamicFpsEnabled", enabled);result.addProperty("dynamicFpsDisabled", disabled);
            if (enabled || !disabled) throw new IllegalStateException("Native Dynamic FPS baseline must be disabled");
        }
        if (versions.containsKey("veil")) {
            requireVersion(versions, "veil", "4.4.0", "4.5.2");
            result.addProperty("veilClassOrigin", Class.forName("foundry.veil.impl.client.render.shader.program.ShaderProgramImpl",
                    false, ClientFixtureProfile.class.getClassLoader()).getProtectionDomain().getCodeSource().getLocation().toExternalForm());
        }
        if (versions.containsKey("iris")) {
            requireVersion(versions, "iris", "1.8.14-beta.1+mc1.21.1");
            var iris = Class.forName("net.irisshaders.iris.Iris");
            result.addProperty("shaderActive", (Boolean) iris.getMethod("isPackInUseQuick").invoke(null));
        }
        return result;
    }

    private static void requireVersion(java.util.Map<String, String> versions, String id, String... expected) {
        if (!java.util.List.of(expected).contains(versions.get(id)))
            throw new IllegalStateException("Unsupported fixture profile provider: " + id + "=" + versions.get(id)
                    + "; expected " + java.util.List.of(expected));
    }
}
