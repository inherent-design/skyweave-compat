/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ClientWingsuitEquipmentProbe;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Caller-side actual result observation; does not replace or repeat item use. */
@Mixin(MultiPlayerGameMode.class)
public abstract class WingsuitEquipmentClientUseWitnessMixin {
    @Inject(method = "useItem", at = @At("HEAD"), require = 1, allow = 1)
    private void skyweave$useHead(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> callback) {
        ClientWingsuitEquipmentProbe.nativeUse(player, hand, null, false);
    }
    @Inject(method = "useItem", at = @At("RETURN"), require = 1)
    private void skyweave$useReturn(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> callback) {
        ClientWingsuitEquipmentProbe.nativeUse(player, hand, callback.getReturnValue(), true);
    }
}
