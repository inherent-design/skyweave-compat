/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import design.inherent.skyweavecompat.client.AerialPoseContext;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import punchymoves.client.animation.ExternalLocomotionControl;

/** Feed the native base-owner boundary; its combat override and release transition remain native. */
@Mixin(targets = "punchymoves.client.PlayerAnimationEngine", remap = false)
abstract class AerialLocomotionSignalMixin {
    @WrapOperation(method = "updateExternalLocomotion", at = @At(value = "INVOKE", target = "Lpunchymoves/client/animation/ExternalLocomotionControl;update(ZIZZZ)Z"), require = 1)
    private static boolean skyweave$suspension(ExternalLocomotionControl control, boolean nativeOwner, int tick,
            boolean override, boolean continuity, boolean fullOwner, Operation<Boolean> original,
            @Local(argsOnly = true) AbstractClientPlayer player) {
        boolean suspended = AerialPoseContext.suspended(player);
        return original.call(control, nativeOwner || suspended, tick, override, continuity, fullOwner || suspended);
    }
}
