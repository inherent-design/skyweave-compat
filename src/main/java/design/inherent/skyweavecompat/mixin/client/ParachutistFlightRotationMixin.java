/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import design.inherent.skyweavecompat.parachutist.FlightRotation;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keep the original flight rotation and its consumer finite at the cosine boundary. */
@Mixin(PlayerRenderer.class)
public abstract class ParachutistFlightRotationMixin {
    @WrapOperation(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At(value = "INVOKE", target = "Ljava/lang/Math;acos(D)D"), require = 1, allow = 1)
    private double skyweave$flightRoundOff(double input, Operation<Double> original) {
        // The native flight rotation can outlive wingsuit eligibility during retirement.
        return original.call(FlightRotation.cosine(input));
    }
}
