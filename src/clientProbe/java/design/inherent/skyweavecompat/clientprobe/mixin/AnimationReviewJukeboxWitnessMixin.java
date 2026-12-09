/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.clientprobe.ClientAnimationReviewProbe;
import design.inherent.skyweavecompat.clientprobe.HeldAttachmentTrace;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = "net.mehvahdjukaar.amendments.client.renderers.JukeboxTileRenderer", remap = false)
abstract class AnimationReviewJukeboxWitnessMixin {
    @WrapMethod(method = "render(Lnet/minecraft/world/level/block/entity/JukeboxBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V", remap = false)
    private void disc(JukeboxBlockEntity tile, float partial, PoseStack poses, MultiBufferSource buffers,
            int light, int overlay, Operation<Void> original) {
        Object token = HeldAttachmentTrace.beginBlockItem(ClientAnimationReviewProbe.jukeboxHeader(tile), poses);
        boolean returned = false;
        try { original.call(tile, partial, poses, buffers, light, overlay); returned = true; }
        finally { HeldAttachmentTrace.end(token, returned); }
    }
}
