/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.bootstrap;

import cpw.mods.modlauncher.api.ITransformer;
import java.util.LinkedHashMap;
import java.util.List;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.neoforgespi.coremod.ICoreMod;

/** Standard NeoForge early service; optional metadata and the canonical flag precede target resolution. */
public final class GrassriseCoreMod implements ICoreMod {
    @Override public Iterable<? extends ITransformer<?>> getTransformers() {
        if (!FMLEnvironment.dist.isClient()) return List.of();
        var versions = new LinkedHashMap<String, String>();
        for (var mod : LoadingModList.get().getMods()) versions.put(mod.getModId(), mod.getVersion().toString());
        if (!versions.containsKey("grassrise_better_lighting") || !versions.containsKey("sodium")
                || GrassriseBackend.nativePath(versions)) return List.of();
        try {
            var snapshot = BootstrapStartup.capture(FMLPaths.CONFIGDIR.get());
            var mode = GrassriseBackend.select(true, snapshot.enabled(GrassriseBackend.KEY), versions);
            var targets = GrassriseBackend.targets(mode, versions.get("iris"));
            if (targets.isEmpty()) return List.of();
            System.getLogger(GrassriseCoreMod.class.getName()).log(System.Logger.Level.INFO,
                    "Selected Grassrise Sodium backend adapter for {0}; shader ABI targets: {1}", versions.get("sodium"), targets.size() > 1);
            return List.of(new GrassriseTransformer(targets, versions.get("sodium")));
        } catch (java.io.IOException failure) {
            throw new IllegalStateException("Cannot select " + GrassriseBackend.KEY + " from " + StartupSnapshot.FILE, failure);
        }
    }
}
