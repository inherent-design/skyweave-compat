/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ClientAnimationReviewProbe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "design.inherent.skyweavecompat.client.fwa.CauldronAnimation", remap = false)
abstract class AnimationReviewCauldronSurfaceWitnessMixin {
    @Inject(method = "render", at = @At("HEAD"), require = 1, allow = 1)
    private void surface(@Coerce Object context, CallbackInfo ci) {
        ClientAnimationReviewProbe.nativeManagedCauldronRender(this, context);
    }
}
