/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.diggydwarff.parachutist.WingsuitRig;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = WingsuitRig.class, remap = false)
public abstract class WingsuitRigMixin {
    @Inject(method = "attach", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private static void skyweave$noNewRig(ItemStack suit, ItemStack canopy, CallbackInfoReturnable<Boolean> callback) {
        callback.setReturnValue(false);
    }
}
