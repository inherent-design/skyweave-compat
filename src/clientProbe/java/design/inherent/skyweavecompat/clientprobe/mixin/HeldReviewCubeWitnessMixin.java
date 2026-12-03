/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.*;
import design.inherent.skyweavecompat.clientprobe.HeldMeshTrace;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ModelPart.Cube.class)
abstract class HeldReviewCubeWitnessMixin {
    @WrapMethod(method = "compile")
    private void cube(PoseStack.Pose pose, VertexConsumer consumer, int light, int overlay, int color,
            Operation<Void> original) {
        Object token = HeldMeshTrace.beginCube((ModelPart.Cube) (Object) this); boolean returned = false;
        try { original.call(pose, consumer, light, overlay, color); returned = true; }
        finally { HeldMeshTrace.endCube(token, returned); }
    }
}
