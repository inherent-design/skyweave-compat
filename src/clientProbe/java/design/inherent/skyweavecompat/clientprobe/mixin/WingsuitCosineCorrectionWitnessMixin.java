/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ClientWingsuitPresentation;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "design.inherent.skyweavecompat.parachutist.FlightRotation", remap = false)
abstract class WingsuitCosineCorrectionWitnessMixin {
    @Inject(method = "cosine(D)D", at = @At("RETURN"), require = 1)
    private static void observed(double input, CallbackInfoReturnable<Double> callback) { ClientWingsuitPresentation.cosineCorrection(input, callback.getReturnValue()); }
}
