/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.construction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Refuse incompatible output before native processing consumes ingredients or fuel. */
@Mixin(targets = "com.voxelutopia.ultramarine.world.block.entity.BrickKilnBlockEntity", remap = false)
abstract class UltramarineKilnOutputMixin {
    @WrapOperation(method = "canBurn", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;isSameItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z"), require = 1, allow = 1)
    private boolean skyweave$matchingOutput(ItemStack existing, ItemStack generated, Operation<Boolean> original) {
        return original.call(existing, generated) && ItemStack.isSameItemSameComponents(existing, generated);
    }
}
