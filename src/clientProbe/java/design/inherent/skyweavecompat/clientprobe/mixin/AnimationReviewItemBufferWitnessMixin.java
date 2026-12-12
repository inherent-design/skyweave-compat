/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import design.inherent.skyweavecompat.clientprobe.HeldAttachmentTrace;
import org.lwjgl.system.MemoryStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.immediate.model.BakedModelEncoder", remap = false)
abstract class AnimationReviewItemBufferWitnessMixin {
    @WrapMethod(method = "writeQuadVertices", remap = false)
    private static void quad(@Coerce Object writer, PoseStack.Pose pose, @Coerce Object quad,
            int color, int light, int overlay, boolean multiplyAlpha, Operation<Void> original) {
        var before = HeldAttachmentTrace.beforeEncoder(pose); Object previous = HeldAttachmentTrace.beginEncoder(quad);
        try {
            original.call(writer, pose, quad, color, light, overlay, multiplyAlpha);
            HeldAttachmentTrace.encoded(before, pose, quad);
            design.inherent.skyweavecompat.clientprobe.LanternSeamWitness.encoded(pose, quad);
            design.inherent.skyweavecompat.clientprobe.DoughPackageReview.encoded(pose);
        } finally { HeldAttachmentTrace.endEncoder(previous); }
    }

    @WrapOperation(method = "writeQuadVertices", at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/api/vertex/buffer/VertexBufferWriter;sodium$push(Lorg/lwjgl/system/MemoryStack;JILcom/mojang/blaze3d/vertex/VertexFormat;)V"),
            require = 1, allow = 1, remap = false)
    private static void submitted(@Coerce Object writer, MemoryStack stack, long address, int count,
            VertexFormat format, Operation<Void> original) {
        Object token = HeldAttachmentTrace.beforeNativePush(writer, address, count, format);
        original.call(writer, stack, address, count, format); HeldAttachmentTrace.nativePushReturned(token);
        design.inherent.skyweavecompat.clientprobe.NativeUseOwnerReview.nativeItemPushReturned(count);
        design.inherent.skyweavecompat.clientprobe.DoughPackageReview.pushed(count);
    }
}
