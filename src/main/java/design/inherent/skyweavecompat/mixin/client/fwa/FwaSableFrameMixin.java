/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client.fwa;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.client.fwa.FwaSableFrame;
import fr.madu59.fwa.anims.Animation;
import fr.madu59.fwa.rendering.AnimationRenderingContext;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "fr.madu59.fwa.FancyWorldAnimationsClient", remap = false)
abstract class FwaSableFrameMixin {
    @WrapOperation(method = "onBlockUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;Z)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;distanceToSqr(Lnet/minecraft/world/phys/Vec3;)D"), require = 2, allow = 2)
    private static double skyweave$creationDistance(Vec3 camera, Vec3 point, Operation<Double> original) {
        return original.call(camera, FwaSableFrame.worldPoint(point));
    }

    @WrapOperation(method = "render(Lfr/madu59/fwa/rendering/AnimationRenderingContext;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/culling/Frustum;isVisible(Lnet/minecraft/world/phys/AABB;)Z"), require = 2, allow = 2)
    private static boolean skyweave$worldCulling(Frustum frustum, AABB bounds, Operation<Boolean> original) {
        return original.call(frustum, FwaSableFrame.worldBounds(bounds));
    }

    @ModifyExpressionValue(method = "render", at = @At(value = "FIELD", target = "Lnet/minecraft/world/phys/Vec3;x:D"), require = 1, allow = 1)
    private static double skyweave$cameraX(double original, @Local BlockPos position) {
        return FwaSableFrame.cameraAxis(original, position, 0);
    }

    @ModifyExpressionValue(method = "render", at = @At(value = "FIELD", target = "Lnet/minecraft/world/phys/Vec3;y:D"), require = 1, allow = 1)
    private static double skyweave$cameraY(double original, @Local BlockPos position) {
        return FwaSableFrame.cameraAxis(original, position, 1);
    }

    @ModifyExpressionValue(method = "render", at = @At(value = "FIELD", target = "Lnet/minecraft/world/phys/Vec3;z:D"), require = 1, allow = 1)
    private static double skyweave$cameraZ(double original, @Local BlockPos position) {
        return FwaSableFrame.cameraAxis(original, position, 2);
    }

    @WrapOperation(method = "renderAnimation", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(DDD)V"), require = 1, allow = 1)
    private static void skyweave$worldDraw(PoseStack stack, double x, double y, double z, Operation<Void> original,
            @Local(argsOnly = true) Animation animation, @Local(argsOnly = true) AnimationRenderingContext context) {
        if (!FwaSableFrame.draw(stack, animation.getPos(), context.getCameraPos(),
                point -> original.call(stack, point.x, point.y, point.z))) original.call(stack, x, y, z);
    }
}
