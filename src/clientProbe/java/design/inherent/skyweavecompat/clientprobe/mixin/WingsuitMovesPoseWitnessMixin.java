/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ClientWingsuitPresentation;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Passive original owner boundaries, with no direct link to optional Moves state. */
@Pseudo
@Mixin(targets = "punchymoves.client.PlayerAnimationEngine", remap = false)
abstract class WingsuitMovesPoseWitnessMixin {
    @Inject(method = "applyPoseBase(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/client/model/PlayerModel;Lpunchymoves/client/PlayerPoseState;)V", at = @At("HEAD"), require = 1)
    private static void before(AbstractClientPlayer actor, PlayerModel<?> model, @Coerce Object state, CallbackInfo callback) { ClientWingsuitPresentation.poseBoundary("moves-before", actor, model); }
    @Inject(method = "applyPoseBase(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/client/model/PlayerModel;Lpunchymoves/client/PlayerPoseState;)V", at = @At("RETURN"), require = 1)
    private static void after(AbstractClientPlayer actor, PlayerModel<?> model, @Coerce Object state, CallbackInfo callback) { ClientWingsuitPresentation.poseBoundary("moves-after", actor, model); }
}
