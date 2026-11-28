/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.wingsuit;

import design.inherent.skyweavecompat.probe.WingsuitEquipmentSessionProbe;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Observe only; never cancel, replace, or repeat the native operation. */
@Mixin(ServerPlayerGameMode.class)
public abstract class WingsuitEquipmentUseTraceMixin {
    @Inject(method = "useItem", at = @At("HEAD"), require = 1, allow = 1)
    private void skyweave$useHead(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand, CallbackInfoReturnable<InteractionResult> callback) {
        WingsuitEquipmentSessionProbe.use(player, hand, null, false);
    }
    @Inject(method = "useItem", at = @At("RETURN"), require = 1)
    private void skyweave$useReturn(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand, CallbackInfoReturnable<InteractionResult> callback) {
        WingsuitEquipmentSessionProbe.use(player, hand, callback.getReturnValue(), true);
    }
}
