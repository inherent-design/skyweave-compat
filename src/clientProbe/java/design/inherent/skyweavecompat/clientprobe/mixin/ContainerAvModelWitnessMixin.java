/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import com.mojang.blaze3d.vertex.*;
import design.inherent.skyweavecompat.clientprobe.ContainerAvReview;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(ModelPart.class)
abstract class ContainerAvModelWitnessMixin {
    @Inject(method="compile",at=@At("HEAD"),require=1)
    private void compiling(PoseStack.Pose pose,VertexConsumer consumer,int light,int overlay,int color,CallbackInfo ci){ContainerAvReview.compile((ModelPart)(Object)this,pose);}
}
