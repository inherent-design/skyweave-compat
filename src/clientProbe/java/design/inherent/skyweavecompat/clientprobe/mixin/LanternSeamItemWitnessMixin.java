/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.clientprobe.LanternSeamWitness;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ItemRenderer.class)
abstract class LanternSeamItemWitnessMixin {
    @WrapMethod(method = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V")
    private void draw(ItemStack stack, ItemDisplayContext context, boolean left, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay, BakedModel model, Operation<Void> original) {
        Object previous = LanternSeamWitness.begin(stack, context, model, pose); boolean returned = false;
        try { original.call(stack, context, left, pose, buffers, light, overlay, model); returned = true; }
        finally { LanternSeamWitness.end(previous, returned); }
    }
}
