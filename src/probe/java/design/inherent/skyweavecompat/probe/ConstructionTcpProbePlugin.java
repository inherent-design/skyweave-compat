package design.inherent.skyweavecompat.probe;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class ConstructionTcpProbePlugin implements IMixinConfigPlugin {
    public void onLoad(String name) {}
    public String getRefMapperConfig() { return null; }
    public boolean shouldApplyMixin(String target, String mixin) {
        if (System.getProperty("neighbors.probe.constructionTcpRoot", "").isEmpty()
                || !net.neoforged.fml.loading.FMLEnvironment.dist.isDedicatedServer()) return false;
        if (mixin.endsWith("EffortlessTcpEntryWitnessMixin")) {
            var provider = net.neoforged.fml.loading.LoadingModList.get().getModFileById("effortlessbuilding");
            return provider != null && provider.getMods().stream().anyMatch(m -> m.getModId().equals("effortlessbuilding") && m.getVersion().toString().equals("4.2"));
        }
        if (mixin.endsWith("CnmTcpEntryWitnessMixin")) {
            var cnm = net.neoforged.fml.loading.LoadingModList.get().getModFileById("clutternomore");
            return cnm != null && cnm.getMods().stream().anyMatch(m -> m.getModId().equals("clutternomore") && m.getVersion().toString().equals("3.1.5+1.21.1"));
        }
        var chalk = net.neoforged.fml.loading.LoadingModList.get().getModFileById("chalk");
        var mortaar = net.neoforged.fml.loading.LoadingModList.get().getModFileById("mortaar");
        return mortaar != null && mortaar.getMods().stream().anyMatch(m -> m.getModId().equals("mortaar") && m.getVersion().toString().equals("1.7.6"))
                && chalk != null && chalk.getMods().stream().anyMatch(m -> m.getModId().equals("chalk") && m.getVersion().toString().equals("2.0.4"));
    }
    public void acceptTargets(Set<String> mine, Set<String> other) {}
    public List<String> getMixins() { return null; }
    public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
    public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
