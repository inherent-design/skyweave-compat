/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.clientprobe.HeldAttachmentTrace;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Coerce;

/** Observe the actual optimized consumer, outside the bypassed vanilla operation chain. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.immediate.model.BakedModelEncoder", remap = false)
abstract class HeldReviewSodiumEncoderWitnessMixin {
    @WrapMethod(method = "writeQuadVertices", remap = false)
    private static void encoded(@Coerce Object writer, PoseStack.Pose pose, @Coerce Object quad,
            int color, int light, int overlay, boolean multiplyAlpha, Operation<Void> original) {
        var before = HeldAttachmentTrace.beforeEncoder(pose);
        original.call(writer, pose, quad, color, light, overlay, multiplyAlpha);
        HeldAttachmentTrace.encoded(before, pose, quad);
    }
}
