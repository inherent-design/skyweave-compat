/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.*;
public final class CanopySessionProbePlugin implements IMixinConfigPlugin {
    public void onLoad(String name) {}
    public String getRefMapperConfig() { return null; }
    public boolean shouldApplyMixin(String target, String mixin) {
        if (!Boolean.getBoolean("neighbors.probe.canopySession") || !net.neoforged.fml.loading.FMLEnvironment.dist.isDedicatedServer()) return false;
        var mod = net.neoforged.fml.loading.LoadingModList.get().getModFileById("parachutist");
        return mod != null && mod.getMods().stream().anyMatch(m -> m.getModId().equals("parachutist") && m.getVersion().toString().equals("1.1.0"));
    }
    public void acceptTargets(Set<String> mine, Set<String> other) {}
    public List<String> getMixins() { return null; }
    public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
    public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
