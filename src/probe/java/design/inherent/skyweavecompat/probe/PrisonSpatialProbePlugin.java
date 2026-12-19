package design.inherent.skyweavecompat.probe;

import java.util.*;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.*;

public final class PrisonSpatialProbePlugin implements IMixinConfigPlugin {
    @Override public List<String> getMixins() {
        return System.getProperty("neighbors.probe.prisonSpatial","").isEmpty()?List.of():List.of("SpatialNoiseWitness");
    }
    @Override public void onLoad(String name) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String target,String name) { return true; }
    @Override public void acceptTargets(Set<String> own,Set<String> other) {}
    @Override public void preApply(String target,ClassNode node,String name,IMixinInfo info) {}
    @Override public void postApply(String target,ClassNode node,String name,IMixinInfo info) {}
}
