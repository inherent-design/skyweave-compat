/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.google.gson.JsonObject;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import design.inherent.skyweavecompat.clientprobe.NativeUseOwnerReview;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observes original render returns/submission inputs, without changing display context or pose. */
@Mixin(ItemRenderer.class)
abstract class NativeUseItemWitnessMixin {
    @WrapMethod(method = "render")
    private void item(ItemStack stack, ItemDisplayContext context, boolean left, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay, BakedModel model, Operation<Void> original) {
        var row = NativeUseOwnerReview.beginItemDraw(stack, context, model); var previous=NativeUseOwnerReview.enterItemDraw(row);
        try { original.call(stack, context, left, pose, buffers, light, overlay, model); if (row != null) row.addProperty("returned", true); }
        finally { NativeUseOwnerReview.leaveItemDraw(previous); }
    }

    @Inject(method = "renderQuadList", at = @At("RETURN"), require = 1)
    private void quads(PoseStack pose, VertexConsumer consumer, List<BakedQuad> quads, ItemStack stack,
            int light, int overlay, CallbackInfo ci) {
        var row = NativeUseOwnerReview.currentItemDraw(); if (row == null || quads.isEmpty()) return;
        row.addProperty("submittedQuads", row.get("submittedQuads").getAsInt() + quads.size());
        if (!row.has("firstSubmissionMatrix")) {
            var matrix = new com.google.gson.JsonArray();
            for (float v : pose.last().pose().get(new float[16])) {
                if (!Float.isFinite(v)) throw new IllegalStateException("Nonfinite original item submission matrix"); matrix.add(v);
            }
            row.add("firstSubmissionMatrix", matrix);
        }
    }
}
