/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ShakerOwnerReview;
import design.inherent.skyweavecompat.clientprobe.CookeryCarryReview;
import design.inherent.skyweavecompat.clientprobe.ExposureCameraReview;
import design.inherent.skyweavecompat.clientprobe.NativeUseOwnerReview;
import design.inherent.skyweavecompat.clientprobe.SwimOwnerTrace;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "punchymoves.client.PlayerAnimationEngine", remap = false)
abstract class ShakerMovesPoseWitnessMixin {
    @Inject(method = "applyPoseBase(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/client/model/PlayerModel;Lpunchymoves/client/PlayerPoseState;)V", at = @At("HEAD"), require = 1)
    private static void before(AbstractClientPlayer actor, PlayerModel<?> model, @Coerce Object state, CallbackInfo ci) { ShakerOwnerReview.pose("moves-before", actor, model); CookeryCarryReview.pose("moves-before", actor, model); ExposureCameraReview.pose("moves-before", actor, model); NativeUseOwnerReview.pose("moves-before", actor, model); SwimOwnerTrace.pose("moves-before", actor, model); }
    @Inject(method = "applyPoseBase(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/client/model/PlayerModel;Lpunchymoves/client/PlayerPoseState;)V", at = @At("RETURN"), require = 1)
    private static void after(AbstractClientPlayer actor, PlayerModel<?> model, @Coerce Object state, CallbackInfo ci) { ShakerOwnerReview.pose("moves-after", actor, model); CookeryCarryReview.pose("moves-after", actor, model); ExposureCameraReview.pose("moves-after", actor, model); NativeUseOwnerReview.pose("moves-after", actor, model); SwimOwnerTrace.pose("moves-after", actor, model); }
    @Inject(method = "finishExternalPose(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/client/model/PlayerModel;Lpunchymoves/client/PlayerPoseState;)V", at = @At("RETURN"), require = 1)
    private static void finish(AbstractClientPlayer actor, PlayerModel<?> model, @Coerce Object state, CallbackInfo ci) { ShakerOwnerReview.pose("moves-finish", actor, model); CookeryCarryReview.pose("moves-finish", actor, model); ExposureCameraReview.pose("moves-finish", actor, model); NativeUseOwnerReview.pose("moves-finish", actor, model); SwimOwnerTrace.pose("moves-finish", actor, model); }
}
