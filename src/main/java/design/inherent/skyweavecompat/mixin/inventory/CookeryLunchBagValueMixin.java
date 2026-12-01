/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.inventory;

import com.github.ysbbbbbb.kaleidoscopecookery.item.TransmutationLunchBagItem;
import design.inherent.skyweavecompat.inventory.CookeryLunchBagCopies;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "com.github.ysbbbbbb.kaleidoscopecookery.item.TransmutationLunchBagItem$ItemContainer", remap = false)
abstract class CookeryLunchBagValueMixin {
    @Inject(method = "equals(Ljava/lang/Object;)Z", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void skyweave$contentEquality(Object other, CallbackInfoReturnable<Boolean> result) {
        var self = (TransmutationLunchBagItem.ItemContainer) (Object) this;
        result.setReturnValue(other instanceof TransmutationLunchBagItem.ItemContainer value
                && CookeryLunchBagCopies.sameContents(self.items(), value.items()));
    }

    @Inject(method = "hashCode()I", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void skyweave$contentHash(CallbackInfoReturnable<Integer> result) {
        result.setReturnValue(CookeryLunchBagCopies.contentsHash(((TransmutationLunchBagItem.ItemContainer) (Object) this).items()));
    }
}
