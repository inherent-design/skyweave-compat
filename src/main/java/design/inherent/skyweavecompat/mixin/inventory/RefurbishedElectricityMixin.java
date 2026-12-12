/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.inventory;

import design.inherent.skyweavecompat.inventory.RefurbishedContentPolicy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.mrcrayfish.furniture.refurbished.electricity.ElectricityTicker", remap = false)
abstract class RefurbishedElectricityMixin {
    @Inject(method = {"addElectricityNode", "earlyTick", "tick"}, at = @At("HEAD"), cancellable = true)
    private void skyweave$disableNetwork(CallbackInfo callback) {
        if (RefurbishedContentPolicy.electricityDisabled()) callback.cancel();
    }
}
