/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.clientprobe.ContainerAvReview;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(BlockEntityRenderDispatcher.class)
abstract class ContainerAvDispatcherWitnessMixin {
    @Inject(method="render",at=@At("HEAD"),require=1)
    private void begin(BlockEntity entity,float partial,PoseStack pose,MultiBufferSource buffers,CallbackInfo ci){ContainerAvReview.beginDraw(entity);}
    @Inject(method="render",at=@At("RETURN"),require=1)
    private void end(BlockEntity entity,float partial,PoseStack pose,MultiBufferSource buffers,CallbackInfo ci){ContainerAvReview.endDraw();}
}
