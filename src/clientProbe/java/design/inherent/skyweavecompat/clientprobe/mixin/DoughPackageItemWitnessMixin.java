/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.clientprobe.DoughPackageReview;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.*;
import org.spongepowered.asm.mixin.Mixin;
@Mixin(ItemRenderer.class)
abstract class DoughPackageItemWitnessMixin {
    @WrapMethod(method="render")
    private void draw(ItemStack stack,ItemDisplayContext context,boolean left,PoseStack pose,MultiBufferSource buffers,int light,int overlay,BakedModel model,Operation<Void> original){var row=DoughPackageReview.beginItem(stack,context,model);var previous=DoughPackageReview.enter(row);try{original.call(stack,context,left,pose,buffers,light,overlay,model);if(row!=null)row.addProperty("returned",true);}finally{DoughPackageReview.leave(previous);}}
}
