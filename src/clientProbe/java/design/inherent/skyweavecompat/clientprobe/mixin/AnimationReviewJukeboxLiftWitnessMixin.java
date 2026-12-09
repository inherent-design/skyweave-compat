/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.clientprobe.ClientAnimationReviewProbe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = "design.inherent.skyweavecompat.client.fwa.JukeboxAnimation", remap = false)
abstract class AnimationReviewJukeboxLiftWitnessMixin {
    @WrapMethod(method = "lift(D)D", remap = false)
    private double lift(double now, Operation<Double> original) {
        double value = original.call(now);
        ClientAnimationReviewProbe.nativeJukeboxLift(this, now, value);
        return value;
    }
}
