/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.mojang.blaze3d.vertex.*;
import design.inherent.skyweavecompat.clientprobe.ClientCanopyPresentation;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observes only original nonempty native cube compilation; never wraps its consumer or changes a pose. */
@Mixin(ModelPart.class)
abstract class CanopyCubeWitnessMixin {
    @Shadow @Final private List<ModelPart.Cube> cubes;
    @Inject(method="compile",at=@At("HEAD"),require=1,allow=1)
    private void cubes(PoseStack.Pose pose,VertexConsumer consumer,int light,int overlay,int color,CallbackInfo ci){
        if(!cubes.isEmpty())ClientCanopyPresentation.compiled((ModelPart)(Object)this,pose,cubes.size());
    }
}
