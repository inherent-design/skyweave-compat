/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import java.util.List;
import java.util.Set;
import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Select the optional menu before Mixin resolves any of its targets. */
public final class PrisonMixinPlugin implements IMixinConfigPlugin {
    @Override public List<String> getMixins() {
        boolean active=false,lootr=false;
        String version=null;
        for (var mod:LoadingModList.get().getMods()) {
            if (mod.getModId().equals("skyweave_resource_patches")) active=true;
            if (mod.getModId().equals("lootr")) lootr="1.21.1-1.11.38.128".equals(mod.getVersion().toString());
            if (mod.getModId().equals(WorkbenchProvider.ID)) version=mod.getVersion().toString();
        }
        var hooks=new java.util.ArrayList<>(workbenchMenus(active,version));
        if (active && lootr) hooks.add("SharedStoresMixin");
        return hooks;
    }

    static List<String> workbenchMenus(boolean active,String version) {
        return active && WorkbenchProvider.supported(version) ? List.of("WorkbenchMenuMixin") : List.of();
    }

    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String target,String mixin) {
        if (!mixin.endsWith(".ExitChatMixin")) return true;
        return LoadingModList.get().getMods().stream()
                .anyMatch(mod -> mod.getModId().equals("skyweave_resource_patches"));
    }
    @Override public void acceptTargets(Set<String> mine,Set<String> others) {}
    @Override public void preApply(String target,ClassNode node,String mixin,IMixinInfo info) {}
    @Override public void postApply(String target,ClassNode node,String mixin,IMixinInfo info) {}
}
