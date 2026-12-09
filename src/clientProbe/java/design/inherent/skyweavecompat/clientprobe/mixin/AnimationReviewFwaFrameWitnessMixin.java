/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ClientAnimationReviewProbe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "fr.madu59.fwa.rendering.AnimationRenderer", remap = false)
abstract class AnimationReviewFwaFrameWitnessMixin {
    @Inject(method = "prepareFrame", at = @At("RETURN"), require = 1, allow = 1)
    private static void prepared(@Coerce Object context, CallbackInfo ci) { ClientAnimationReviewProbe.nativeFwaPrepared(context); }
}
