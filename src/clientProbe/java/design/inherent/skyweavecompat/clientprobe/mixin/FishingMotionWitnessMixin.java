/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.clientprobe.FishingMotionTrace;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.pockyl.handson_fishing.client.rod.HungFish", remap = false)
abstract class FishingMotionWitnessMixin {
    @WrapMethod(method = "draw")
    private static boolean draw(int id, Item fish, Level level, Vec3 position, PoseStack matrix,
            MultiBufferSource buffers, int light, Vec3 anchor, Vector3f direction, float scale,
            Vec3 planeDirection, float time, float partial, Operation<Boolean> original) {
        Object token = FishingMotionTrace.begin(id, fish, position, matrix, anchor, direction, scale, planeDirection, time, partial);
        boolean completed = false, returned = false;
        try {
            returned = original.call(id, fish, level, position, matrix, buffers, light, anchor, direction, scale, planeDirection, time, partial);
            completed = true; return returned;
        } finally { FishingMotionTrace.end(token, completed, returned, matrix); }
    }

    @WrapOperation(method = "draw", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"), require = 1, allow = 1)
    private static void renderer(EntityRenderer<?> renderer, Entity entity, float yaw, float partial,
            PoseStack matrix, MultiBufferSource buffers, int light, Operation<Void> original) {
        FishingMotionTrace.renderer(renderer, entity, yaw, partial, matrix);
        original.call(renderer, entity, yaw, partial, matrix, buffers, light);
        FishingMotionTrace.rendererReturned(matrix);
    }
}
