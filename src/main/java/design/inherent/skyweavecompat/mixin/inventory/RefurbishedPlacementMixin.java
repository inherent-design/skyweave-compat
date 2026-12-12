/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.inventory;

import design.inherent.skyweavecompat.inventory.RefurbishedContentPolicy;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
abstract class RefurbishedPlacementMixin {
    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void skyweave$place(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> result) {
        if (RefurbishedContentPolicy.disabled(context.getItemInHand())
                || RefurbishedContentPolicy.disabled(((BlockItem) (Object) this).getBlock().defaultBlockState()))
            result.setReturnValue(InteractionResult.FAIL);
    }
}
