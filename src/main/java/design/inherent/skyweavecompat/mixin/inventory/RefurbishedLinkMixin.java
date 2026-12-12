/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.inventory;

import design.inherent.skyweavecompat.inventory.RefurbishedContentPolicy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.mrcrayfish.furniture.refurbished.electricity.LinkManager", remap = false)
abstract class RefurbishedLinkMixin {
    @Inject(method = {"onNodeInteract", "onPlayerTick"}, at = @At("HEAD"), cancellable = true)
    private void skyweave$disableLinks(CallbackInfo callback) {
        if (RefurbishedContentPolicy.electricityDisabled()) callback.cancel();
    }
}
