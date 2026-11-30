/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.inventory;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import design.inherent.skyweavecompat.cookery.SickleHarvests;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Only the sickle event's native perennial harvest may pass the hand-harvest sickle guard. */
@Mixin(targets = {
        "com.github.ysbbbbbb.kaleidoscopecookery.block.crop.BaseCropBlock",
        "com.github.ysbbbbbb.kaleidoscopecookery.block.crop.ChiliCropBlock",
        "com.github.ysbbbbbb.kaleidoscopecookery.block.crop.TeaTreeBlock"
})
abstract class CookeryHarvestInteractionMixin {
    @ModifyExpressionValue(method = "useItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z"), require = 1, allow = 1)
    private boolean skyweave$nativeHarvest(boolean sickle, ItemStack stack, BlockState state, Level level,
            BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return sickle && !SickleHarvests.nativeHarvest(player, level, pos);
    }
}
