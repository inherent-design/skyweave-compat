/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.github.ysbbbbbb.kaleidoscopecookery.blockentity.kitchen.SteamerBlockEntity;
import com.github.ysbbbbbb.kaleidoscopecookery.client.render.block.SteamerBlockEntityRender;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.clientprobe.ClientCookerySteamerPresentation;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Reads the actual input pose; the original renderer and item call each execute once. */
@Mixin(value = SteamerBlockEntityRender.class, remap = false)
abstract class SteamerWorldPresentationMixin {
    @WrapMethod(method = "render(Lcom/github/ysbbbbbb/kaleidoscopecookery/blockentity/kitchen/SteamerBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V")
    private void world(SteamerBlockEntity entity, float delta, PoseStack pose, MultiBufferSource buffers, int light, int overlay, Operation<Void> original) {
        var previous = ClientCookerySteamerPresentation.beginWorld(entity, pose);
        try { original.call(entity, delta, pose, buffers, light, overlay); }
        finally { ClientCookerySteamerPresentation.endWorld(previous); }
    }
    @WrapOperation(method = "renderItems", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V"), require = 1)
    private void item(ItemRenderer renderer, ItemStack stack, ItemDisplayContext context, boolean left, PoseStack pose, MultiBufferSource buffers, int light, int overlay, BakedModel model, Operation<Void> original) {
        var before = stack.copy(); ClientCookerySteamerPresentation.worldItem(stack, pose, model);
        original.call(renderer, stack, context, left, pose, buffers, light, overlay, model);
        ClientCookerySteamerPresentation.unchanged(before, stack);
    }
}
