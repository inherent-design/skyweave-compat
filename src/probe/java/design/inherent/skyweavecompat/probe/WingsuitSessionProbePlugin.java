/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class WingsuitSessionProbePlugin implements IMixinConfigPlugin {
    public void onLoad(String name) {}
    public String getRefMapperConfig() { return null; }
    public boolean shouldApplyMixin(String target, String mixin) {
        if (mixin.endsWith("RopeFallResultTraceMixin")) return Boolean.getBoolean("neighbors.probe.ropeLanding");
        if (mixin.endsWith("RopeFlightCommandTraceMixin")) return Boolean.getBoolean("neighbors.probe.ropeRestart");
        if (mixin.endsWith("RopePacketTraceMixin")) return Boolean.getBoolean("neighbors.probe.ropeSession");
        if (mixin.endsWith("GrappleCanopyMovementTraceMixin")) return Boolean.getBoolean("neighbors.probe.canopyMovementTrace");
        if (mixin.endsWith("GrappleWingKeyTraceMixin")) return Boolean.getBoolean("neighbors.probe.grappleWing");
        if (mixin.endsWith("WingsuitEquipmentMenuTraceMixin")) return Boolean.getBoolean("neighbors.probe.wingsuitEquipmentMenu");
        return Boolean.getBoolean(mixin.endsWith("WingsuitEquipmentUseTraceMixin") ? "neighbors.probe.wingsuitEquipment" : "neighbors.probe.wingsuitSession");
    }
    public void acceptTargets(Set<String> own, Set<String> other) {}
    public List<String> getMixins() { return null; }
    public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
    public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
