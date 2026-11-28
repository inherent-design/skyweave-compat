/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Preserve the provider's native non-cosmetic Body lookup, without its chest alternative. */
@Mixin(targets = "com.diggydwarff.parachutist.WingsuitState", remap = false)
public abstract class WingsuitEquipmentStateMixin {
    @WrapOperation(method = "equipped", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;"),
            require = 1, allow = 1)
    private static ItemStack skyweave$bodySource(Player player, EquipmentSlot slot, Operation<ItemStack> original) {
        original.call(player, slot);
        return ItemStack.EMPTY;
    }
}
