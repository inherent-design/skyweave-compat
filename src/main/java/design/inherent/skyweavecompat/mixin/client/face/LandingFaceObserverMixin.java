/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client.face;

import design.inherent.skyweavecompat.client.FaceLandingPolicy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Changes only freshly assembled face cues, before the native editor's explicit previews. */
@Mixin(targets = "punchymoves.client.face.FaceObserver", remap = false)
abstract class LandingFaceObserverMixin {
    @Inject(method = "cues(Lpunchymoves/client/face/api/FacePose;Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/client/model/PlayerModel;)Lpunchymoves/client/face/FaceCues;",
            at = @At("RETURN"), require = 1, allow = 1)
    private static void skyweave$damageAwareLanding(CallbackInfoReturnable<Object> callback) {
        var cues = (LandingFaceCuesAccess) callback.getReturnValue();
        cues.skyweave$landingWeight(FaceLandingPolicy.weight(
                cues.skyweave$landingWeight(), cues.skyweave$hurt(), cues.skyweave$hurtTicks()));
    }
}
