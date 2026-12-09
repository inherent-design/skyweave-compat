/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.clientprobe.HeldMeshTrace;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(LivingEntityRenderer.class)
abstract class HeldReviewPlayerRenderWitnessMixin {
    @Shadow protected EntityModel<?> model;
    @WrapMethod(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V")
    private void player(LivingEntity actor, float yaw, float partial, PoseStack pose, MultiBufferSource buffers,
            int light, Operation<Void> original) {
        Object token = HeldMeshTrace.beginPlayer(actor, model);
        boolean returned = false;
        try { original.call(actor, yaw, partial, pose, buffers, light); returned = true; }
        finally { HeldMeshTrace.endPlayer(token, returned); }
    }
}
