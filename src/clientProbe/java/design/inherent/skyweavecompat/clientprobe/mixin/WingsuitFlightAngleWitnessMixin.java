/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.Local;
import design.inherent.skyweavecompat.clientprobe.ClientWingsuitPresentation;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerRenderer.class)
abstract class WingsuitFlightAngleWitnessMixin {
    @WrapOperation(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V", at = @At(value = "INVOKE", target = "Ljava/lang/Math;acos(D)D"), require = 1, allow = 1)
    private double observed(double input, Operation<Double> original, @Local(argsOnly = true) AbstractClientPlayer actor) {
        double result = original.call(input); ClientWingsuitPresentation.flightAngle(actor, input, result); return result;
    }
}
