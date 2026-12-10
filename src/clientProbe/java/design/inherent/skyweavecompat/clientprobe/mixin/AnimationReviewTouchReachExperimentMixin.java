/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import design.inherent.skyweavecompat.clientprobe.ClientAnimationReviewProbe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import strm.touchnmotion.interaction.InteractionContext;

/** Explicit task-fixture A/B only; no production policy or foreign motion implementation. */
@Pseudo
@Mixin(targets = "strm.touchnmotion.blockuse.BlockUse", remap = false)
abstract class AnimationReviewTouchReachExperimentMixin {
    @WrapOperation(method = "collect", at = @At(value = "INVOKE",
            target = "Lstrm/touchnmotion/blockuse/BlockTarget;reachPose()Z"), require = 2, allow = 2)
    private boolean reach(@Coerce Object target, Operation<Boolean> original,
            @Local(argsOnly = true) InteractionContext context) {
        return ClientAnimationReviewProbe.nativeCauldronReachPolicy(context, target, original.call(target), "reachPose");
    }
    @WrapOperation(method = "collect", at = @At(value = "INVOKE",
            target = "Lstrm/touchnmotion/blockuse/BlockTarget;balancesReach()Z"), require = 1, allow = 1)
    private boolean balance(@Coerce Object target, Operation<Boolean> original,
            @Local(argsOnly = true) InteractionContext context) {
        return ClientAnimationReviewProbe.nativeCauldronReachPolicy(context, target, original.call(target), "balancesReach");
    }
}
