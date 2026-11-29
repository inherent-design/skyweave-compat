/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.diggydwarff.parachutist.client.WingsuitLayer;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.*;
import design.inherent.skyweavecompat.clientprobe.ClientWingsuitPresentation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = WingsuitLayer.class, remap = false)
abstract class WingsuitLayerWitnessMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V", at = @At("HEAD"), require = 1)
    private void before(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float a, float b, float c, float d, float e, float f, CallbackInfo callback) { ClientWingsuitPresentation.layerOwner(this,player,pose);ClientWingsuitPresentation.begin(player, pose); }
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V", at = @At("RETURN"), require = 1)
    private void after(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float a, float b, float c, float d, float e, float f, CallbackInfo callback) { ClientWingsuitPresentation.end(player, pose); }
    @WrapOperation(method = "part", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/geom/ModelPart;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V"), require = 1, allow = 1)
    private static void cloth(ModelPart part, PoseStack pose, VertexConsumer buffer, int light, int overlay, Operation<Void> original,
            @Local(argsOnly = true, ordinal = 1) ModelPart limb, @Local(argsOnly = true, ordinal = 0) boolean slim, @Local(argsOnly = true, ordinal = 1) boolean arm) {
        original.call(part, pose, buffer, light, overlay);
        ClientWingsuitPresentation.part(limb, slim, arm);
    }
    @Inject(method = "quad", at = @At("RETURN"), require = 1)
    private static void quad(PoseStack pose, VertexConsumer buffer, int light, float[][] points, float u0, float u1, float v0, float v1, CallbackInfo callback) { ClientWingsuitPresentation.quad(); }
    @WrapOperation(method = "quad", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;addVertex(Lorg/joml/Matrix4f;FFF)Lcom/mojang/blaze3d/vertex/VertexConsumer;"), require = 1, allow = 1)
    private static VertexConsumer vertex(VertexConsumer buffer, Matrix4f pose, float x, float y, float z, Operation<VertexConsumer> original) {
        var result = original.call(buffer, pose, x, y, z); ClientWingsuitPresentation.vertex(); return result;
    }
}
