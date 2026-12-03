/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.clientprobe.ClientHeldReviewProbe;
import design.inherent.skyweavecompat.clientprobe.HeldAttachmentTrace;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemRenderer.class)
abstract class HeldReviewItemWitnessMixin {
    @Inject(method = "renderModelLists", at = @At("HEAD"), require = 1)
    private void modelDispatched(BakedModel model, ItemStack stack, int light, int overlay,
            PoseStack pose, VertexConsumer consumer, CallbackInfo ci) {
        HeldAttachmentTrace.modelDispatch(model, "ItemRenderer.renderModelLists HEAD");
    }

    @WrapOperation(method = "renderModelLists", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;renderQuadList(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Ljava/util/List;Lnet/minecraft/world/item/ItemStack;II)V"), require = 1)
    private void emitted(ItemRenderer renderer, PoseStack pose, VertexConsumer consumer, List<BakedQuad> quads,
            ItemStack stack, int light, int overlay, Operation<Void> original) {
        var before = HeldAttachmentTrace.beforeEmitter(pose);
        original.call(renderer, pose, consumer, quads, stack, light, overlay);
        HeldAttachmentTrace.emitted(before, pose, quads, stack);
    }

    @Inject(method = "render", at = @At("RETURN"), require = 1)
    private void rendered(ItemStack stack, ItemDisplayContext context, boolean left, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay, BakedModel model, CallbackInfo ci) {
        ClientHeldReviewProbe.trace("ItemRenderer.render RETURN " + context, null, stack, pose, null);
    }
}
