/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ClientDirectSourceLandingProbe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Read-only native flare observation; never changes the original state or motion. */
@Mixin(targets = "com.diggydwarff.parachutist.CanopyFlare", remap = false)
abstract class CanopyFlareWitnessMixin {
    @Shadow private int travel;
    @Shadow private double reserve;
    @Inject(method = "advance", at = @At("RETURN"), require = 1, allow = 1)
    private void observed(boolean held, double horizontal, double vertical, double cruise, double sink, CallbackInfo ci) {
        ClientDirectSourceLandingProbe.observeFlare(held, travel, reserve, horizontal, vertical);
    }
}
