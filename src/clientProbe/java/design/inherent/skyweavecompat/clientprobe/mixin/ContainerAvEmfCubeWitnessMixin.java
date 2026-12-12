/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.*;
import design.inherent.skyweavecompat.clientprobe.ContainerAvReview;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
/** EMF's own public compile calls cubes directly; it bypasses native ModelPart's private compile. */
@Mixin(targets="traben.entity_model_features.models.parts.EMFModelPart",remap=false)
abstract class ContainerAvEmfCubeWitnessMixin {
    @WrapOperation(method="compile",at=@At(value="INVOKE",target="Lnet/minecraft/client/model/geom/ModelPart$Cube;compile(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"),require=1,allow=1)
    private void originalCube(ModelPart.Cube cube,PoseStack.Pose pose,VertexConsumer vertices,int light,int overlay,int color,Operation<Void> original){
        original.call(cube,pose,vertices,light,overlay,color);
        ContainerAvReview.compile((ModelPart)(Object)this,pose);
    }
}
