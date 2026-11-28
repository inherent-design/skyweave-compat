/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ClientWingsuitSessionProbe;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Explicit adversarial fixture entry after original teleport acknowledgment; never a production adapter. */
@Mixin(ClientPacketListener.class)
public abstract class WingsuitEarlyPacketClientTraceMixin {
    @Inject(method = "handleMovePlayer", at = @At("RETURN"), require = 1)
    private void skyweave$afterNativeTeleport(ClientboundPlayerPositionPacket packet, CallbackInfo callback) {
        ClientWingsuitSessionProbe.originalTeleportHandled(packet);
    }
}
