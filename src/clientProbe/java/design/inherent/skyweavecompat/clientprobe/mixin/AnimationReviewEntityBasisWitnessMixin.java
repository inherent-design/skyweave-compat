/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.clientprobe.HeldMeshTrace;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

/** Observe the actual parent pose and relative arguments; never replace caller coordinates. */
@Mixin(EntityRenderDispatcher.class)
abstract class AnimationReviewEntityBasisWitnessMixin {
    @WrapMethod(method = "render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V")
    private void basis(Entity actor, double x, double y, double z, float yaw, float partial,
            PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original) {
        Object token = actor instanceof LivingEntity living ? HeldMeshTrace.beginEntity(living, x, y, z, partial, pose) : null;
        boolean returned = false;
        try { original.call(actor, x, y, z, yaw, partial, pose, buffers, light); returned = true; }
        finally { if (token != null) HeldMeshTrace.endEntity(token, returned); }
    }
}
