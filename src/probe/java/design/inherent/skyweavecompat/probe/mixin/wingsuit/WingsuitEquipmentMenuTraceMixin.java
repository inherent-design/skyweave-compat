/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.wingsuit;

import design.inherent.skyweavecompat.probe.WingsuitEquipmentSessionProbe;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Passive original packet-handler witness; no menu click or cancellation is supplied here. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class WingsuitEquipmentMenuTraceMixin {
    @Shadow public net.minecraft.server.level.ServerPlayer player;
    @Inject(method = "handleContainerClick", at = @At("HEAD"), require = 1, allow = 1)
    private void skyweave$menuHead(ServerboundContainerClickPacket packet, CallbackInfo callback) {
        WingsuitEquipmentSessionProbe.menuClick(player, packet, false);
    }
    @Inject(method = "handleContainerClick", at = @At("RETURN"), require = 1)
    private void skyweave$menuReturn(ServerboundContainerClickPacket packet, CallbackInfo callback) {
        WingsuitEquipmentSessionProbe.menuClick(player, packet, true);
    }
}
