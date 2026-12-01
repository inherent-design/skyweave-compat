/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ClientCuriosBreakProbe;
import io.wispforest.accessories.networking.client.AccessoryBreak;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observe the original native handler after it returns; no packet replacement. */
@Mixin(AccessoryBreak.class)
public abstract class CuriosBreakClientWitnessMixin {
    @Inject(method = "handlePacket", at = @At("RETURN"), require = 1, allow = 1)
    private static void skyweave$nativeBreak(AccessoryBreak packet, Player player, CallbackInfo callback) {
        ClientCuriosBreakProbe.notification(packet.entityId(), packet.slotName(), packet.slotIndex());
    }
}
