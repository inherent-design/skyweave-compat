package design.inherent.skyweavecompat.mixin.inventory;

import com.llamalad7.mixinextras.sugar.Local;
import design.inherent.skyweavecompat.inventory.FreeAnvilRepair;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(targets = "fuzs.easyanvils.world.inventory.ModAnvilMenu", remap = false)
abstract class EasyAnvilsFreeRepairsMixin {
    // This is the rename flag's single read inside the native zero-total-cost branch.
    @ModifyVariable(method = "createResult(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;Ljava/lang/String;)V",
            at = @At("LOAD"), index = 11, require = 1, allow = 1,
            slice = @Slice(from = @At(value = "INVOKE",
                    target = "Lfuzs/puzzleslib/api/core/v1/CommonAbstractions;isBookEnchantable(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z")))
    private boolean skyweave$validFreeRepair(boolean renamed,
            @Local(argsOnly = true, ordinal = 0) ItemStack input,
            @Local(argsOnly = true, ordinal = 1) ItemStack donor,
            @Local(index = 4) ItemStack output) {
        return renamed || FreeAnvilRepair.improvesDurability(input, donor, output);
    }
}
