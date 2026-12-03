/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.VertexConsumer;
import design.inherent.skyweavecompat.clientprobe.ClientAnimationReviewProbe;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "einstein.subtle_effects.particle.FlatPlaneParticle", remap = false)
abstract class AnimationReviewRippleVertexWitnessMixin {
    @Inject(method = "renderVertex", at = @At("RETURN"), require = 1, allow = 1)
    private void vertex(VertexConsumer buffer, Quaternionf rotation, float x, float y, float z,
            float xOffset, float yOffset, float size, float u, float v, int light, CallbackInfo ci,
            @Local Vector3f emitted) {
        ClientAnimationReviewProbe.nativeRippleVertex(this, emitted, u, v);
    }
}
