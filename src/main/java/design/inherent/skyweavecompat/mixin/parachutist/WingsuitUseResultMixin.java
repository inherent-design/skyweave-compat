/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.diggydwarff.parachutist.WingsuitItem;
import com.diggydwarff.parachutist.WingsuitState;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Preserve native routing/preferences and report only accepted prediction or an actual completed Body equip. */
@Mixin(CommonHooks.class)
public abstract class WingsuitUseResultMixin {
    @Inject(method = "onItemRightClick", at = @At("HEAD"), require = 1, allow = 1)
    private static void skyweave$captureIncoming(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> callback,
            @Share("skyweaveIncomingWing") LocalRef<ItemStack> incoming,
            @Share("skyweavePreviousWing") LocalRef<ItemStack> previous) {
        var held = player.getItemInHand(hand);
        if (!(held.getItem() instanceof WingsuitItem)) return;
        incoming.set(held.copy()); previous.set(WingsuitState.equipped(player));
    }

    @ModifyReturnValue(method = "onItemRightClick", at = @At("RETURN"), require = 1)
    private static InteractionResult skyweave$acceptedBodyUse(InteractionResult result, Player player, InteractionHand hand,
            @Local PlayerInteractEvent.RightClickItem event,
            @Share("skyweaveIncomingWing") LocalRef<ItemStack> incoming,
            @Share("skyweavePreviousWing") LocalRef<ItemStack> previous) {
        if (result != null || incoming.get() == null) return result;
        // The native owner publishes accepted prediction but deliberately leaves client equipment untouched.
        if (player.level().isClientSide && event.getCancellationResult().consumesAction()) return event.getCancellationResult();
        var after = WingsuitState.equipped(player);
        return after != previous.get() && !after.isEmpty() && ItemStack.matches(after, incoming.get())
                ? InteractionResult.sidedSuccess(player.level().isClientSide) : null;
    }
}
