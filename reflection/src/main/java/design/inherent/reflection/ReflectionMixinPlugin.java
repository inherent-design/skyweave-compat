/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection;

import java.util.List;
import java.util.Set;
import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Select only tested private camera hooks before resolving foreign classes. */
public final class ReflectionMixinPlugin implements IMixinConfigPlugin {
    @Override public List<String> getMixins() {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return List.of();
        var versions=new java.util.HashMap<String,String>();
        for (var mod:LoadingModList.get().getMods()) versions.put(mod.getModId(),mod.getVersion().toString());
        return select(versions);
    }

    static List<String> select(java.util.Map<String,String> versions) {
        if (!("4.6.0".equals(versions.get("veil")) || "4.6.1".equals(versions.get("veil"))) || !"1.8.14-beta.1+mc1.21.1".equals(versions.get("iris"))) return List.of();
        var hooks=new java.util.ArrayList<>(List.of("IrisMirrorProgramsMixin",
                "IrisMirrorKeyMixin","IrisMirrorSettingsMixin"));
        if ("2.3.1".equals(versions.get("mc2_interactivefoliage"))) hooks.add("MirrorFoliageMixin");
        if ("3.4.1".equals(versions.get("distanthorizons")) || "3.5.0".equals(versions.get("distanthorizons"))) hooks.add("MirrorLodMixin");
        if ("0.8.15+mc1.21.1".equals(versions.get("sodium"))) hooks.add("MirrorTerrainMixin");
        return hooks;
    }

    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String target,String mixin) {
        return true;
    }
    @Override public void acceptTargets(Set<String> mine,Set<String> others) {}
    @Override public void preApply(String target,ClassNode node,String mixin,IMixinInfo info) {}
    @Override public void postApply(String target,ClassNode node,String mixin,IMixinInfo info) {}
}
