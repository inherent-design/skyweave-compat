/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.clientprobe.ClientHeldReviewProbe;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.mehvahdjukaar.amendments.client.renderers.HeldItemRenderUtils", remap = false)
abstract class HeldReviewBlockWitnessMixin {
    @Inject(method = "renderBlockModelAsItem", at = @At("RETURN"), require = 1, allow = 1)
    private static void block(ItemStack stack, BlockState state, PoseStack pose, MultiBufferSource buffers,
            int light, boolean left, CallbackInfo ci) {
        ClientHeldReviewProbe.trace("Amendments block-model helper RETURN", null, stack, pose, null);
    }
}
