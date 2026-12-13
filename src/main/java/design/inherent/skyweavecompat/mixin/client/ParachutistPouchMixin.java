/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client;

import com.diggydwarff.parachutist.client.ParachuteLayer;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

/** Suppress only redundant provider pouch meshes, without mutating shared model visibility. */
@Mixin(value = ParachuteLayer.class, remap = false)
abstract class ParachutistPouchMixin {
    @Shadow @Final private ModelPart pack;
    @Shadow @Final private ModelPart packDetails;
    @WrapWithCondition(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V",
            slice = @Slice(from = @At(value = "FIELD", target = "Lcom/diggydwarff/parachutist/client/ParachuteLayer;pack:Lnet/minecraft/client/model/geom/ModelPart;"),
                    to = @At(value = "FIELD", target = "Lcom/diggydwarff/parachutist/client/ParachuteLayer;harness:Lnet/minecraft/client/model/geom/ModelPart;")),
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/geom/ModelPart;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V"), require = 2, allow = 2)
    private boolean skyweave$hidePouch(ModelPart part, PoseStack pose, VertexConsumer buffer, int light, int overlay) {
        return part != pack && part != packDetails;
    }
}
