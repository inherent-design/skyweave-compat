/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ClientWingsuitPresentation;
import java.util.UUID;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Pseudo
@Mixin(targets = "strm.touchnmotion.cape.CapeAndElytra", remap = false)
abstract class WingsuitCapeTurnWitnessMixin {
    @Inject(method = "turned(Ljava/util/UUID;F)V", at = @At("HEAD"), require = 1)
    private static void before(UUID actor, float angle, CallbackInfo callback) { ClientWingsuitPresentation.capeTurn(actor, angle, "turn-store"); }
    @Inject(method = "turned(Ljava/util/UUID;)F", at = @At("RETURN"), require = 1)
    private static void returned(UUID actor, CallbackInfoReturnable<Float> callback) { ClientWingsuitPresentation.capeTurn(actor, callback.getReturnValue(), "turn-read"); }
}
