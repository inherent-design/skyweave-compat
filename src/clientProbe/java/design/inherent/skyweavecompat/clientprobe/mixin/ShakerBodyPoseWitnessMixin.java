/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.clientprobe.ShakerOwnerReview;
import design.inherent.skyweavecompat.clientprobe.CookeryCarryReview;
import design.inherent.skyweavecompat.clientprobe.ExposureCameraReview;
import design.inherent.skyweavecompat.clientprobe.NativeUseOwnerReview;
import design.inherent.skyweavecompat.clientprobe.SwimOwnerTrace;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
abstract class ShakerBodyPoseWitnessMixin {
    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"), require = 1)
    private void begin(LivingEntity actor, float yaw, float partial, PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo ci) { ShakerOwnerReview.beginRender(actor); CookeryCarryReview.beginRender(actor); ExposureCameraReview.beginRender(actor); NativeUseOwnerReview.beginRender(actor); SwimOwnerTrace.beginRender(actor); }
    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"), require = 1)
    private void body(LivingEntity actor, float yaw, float partial, PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (((LivingEntityRenderer<?, ?>) (Object) this).getModel() instanceof HumanoidModel<?> model) {
            ShakerOwnerReview.pose("body-final", actor, model); CookeryCarryReview.pose("body-final", actor, model); ExposureCameraReview.pose("body-final", actor, model); NativeUseOwnerReview.pose("body-final", actor, model); SwimOwnerTrace.pose("body-final", actor, model);
        }
    }
}
