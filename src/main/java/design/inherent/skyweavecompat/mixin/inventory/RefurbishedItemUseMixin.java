/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.inventory;

import design.inherent.skyweavecompat.inventory.RefurbishedContentPolicy;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Retain old stacks for recovery, while refusing their ordinary use and consumption. */
@Mixin(ItemStack.class)
abstract class RefurbishedItemUseMixin {
    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
    private void skyweave$useOn(UseOnContext context, CallbackInfoReturnable<InteractionResult> result) {
        if (RefurbishedContentPolicy.disabled((ItemStack) (Object) this)) result.setReturnValue(InteractionResult.FAIL);
    }
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void skyweave$use(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResultHolder<ItemStack>> result) {
        ItemStack stack = (ItemStack) (Object) this;
        if (RefurbishedContentPolicy.disabled(stack)) result.setReturnValue(InteractionResultHolder.fail(stack));
    }
    @Inject(method = "finishUsingItem", at = @At("HEAD"), cancellable = true)
    private void skyweave$finish(Level level, LivingEntity entity, CallbackInfoReturnable<ItemStack> result) {
        ItemStack stack = (ItemStack) (Object) this;
        if (RefurbishedContentPolicy.disabled(stack)) result.setReturnValue(stack);
    }
}
