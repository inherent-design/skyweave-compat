/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.inventory;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Disable only the native sickle use action; recipes and item custody stay with their owners. */
@Mixin(targets = "com.github.ysbbbbbb.kaleidoscopecookery.item.SickleItem", remap = false)
abstract class CookeryDisableSickleMixin {
    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true, require = 1)
    private void skyweave$disableUse(UseOnContext context, CallbackInfoReturnable<InteractionResult> result) {
        result.setReturnValue(InteractionResult.PASS);
    }
}
