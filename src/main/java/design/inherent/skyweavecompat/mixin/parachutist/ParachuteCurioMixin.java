/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.theillusivec4.curios.api.SlotContext;

/** The native canopy item is a crafting assembly, not independent accessory equipment. */
@Mixin(targets = "com.diggydwarff.parachutist.CuriosCompat$1", remap = false)
public abstract class ParachuteCurioMixin {
    @Inject(method = {"canEquip", "canEquipFromUse"}, at = @At("HEAD"), cancellable = true,
            require = 2, allow = 2)
    private void skyweave$assemblyIsNotEquipment(SlotContext context, ItemStack stack,
            CallbackInfoReturnable<Boolean> callback) {
        callback.setReturnValue(false);
    }
}
