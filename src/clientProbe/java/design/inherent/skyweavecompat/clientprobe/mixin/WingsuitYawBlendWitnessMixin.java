/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ClientWingsuitPresentation;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "punchymoves.client.render.AvatarRenderStateTracker", remap = false)
abstract class WingsuitYawBlendWitnessMixin {
    @Inject(method = "applyBodyRotationBlend(Lnet/minecraft/client/player/AbstractClientPlayer;Lpunchymoves/client/PlayerPoseState;F)V", at = @At("HEAD"), require = 1)
    private static void before(AbstractClientPlayer actor, @Coerce Object state, float partialTick, CallbackInfo callback) { ClientWingsuitPresentation.yawSource("body-blend-before", actor, state, partialTick, null); }
    @Inject(method = "applyBodyRotationBlend(Lnet/minecraft/client/player/AbstractClientPlayer;Lpunchymoves/client/PlayerPoseState;F)V", at = @At("RETURN"), require = 1)
    private static void after(AbstractClientPlayer actor, @Coerce Object state, float partialTick, CallbackInfo callback) { ClientWingsuitPresentation.yawSource("body-blend-after", actor, state, partialTick, null); }
}
