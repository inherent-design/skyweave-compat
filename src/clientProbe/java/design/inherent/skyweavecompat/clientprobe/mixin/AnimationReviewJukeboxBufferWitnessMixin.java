/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import design.inherent.skyweavecompat.clientprobe.HeldAttachmentTrace;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BufferBuilder.class)
abstract class AnimationReviewJukeboxBufferWitnessMixin {
    @Shadow private long vertexPointer;
    @Shadow @Final private int vertexSize;
    @Shadow @Final private int[] offsetsByElement;

    @Inject(method = "addVertex(FFF)Lcom/mojang/blaze3d/vertex/VertexConsumer;", at = @At("RETURN"), require = 1, allow = 1)
    private void written(float x, float y, float z, CallbackInfoReturnable<VertexConsumer> ci) {
        if (!HeldAttachmentTrace.jukeboxVertexActive()) return;
        int element = VertexFormatElement.POSITION.id();
        int offset = element < offsetsByElement.length ? offsetsByElement[element] : -1;
        HeldAttachmentTrace.jukeboxVertexWritten(this, vertexPointer, vertexSize, offset, x, y, z, ci.getReturnValue() == (Object) this);
    }
}
