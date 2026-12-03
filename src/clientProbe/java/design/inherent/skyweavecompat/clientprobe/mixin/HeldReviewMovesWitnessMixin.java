/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.clientprobe.ClientHeldReviewProbe;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import punchymoves.client.animation.LocomotionController.ItemPose;

@Pseudo
@Mixin(targets = "punchymoves.client.render.HeldItemAnimation", remap = false)
abstract class HeldReviewMovesWitnessMixin {
    @Inject(method = "apply", at = @At("RETURN"), require = 1, allow = 1)
    private static void applied(PoseStack pose, ItemPose item, CallbackInfo ci) {
        ClientHeldReviewProbe.trace("Moves held-item apply RETURN", null, null, pose, null);
    }
}
