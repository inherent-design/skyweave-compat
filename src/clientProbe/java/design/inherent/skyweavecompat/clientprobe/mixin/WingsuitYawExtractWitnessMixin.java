/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ClientWingsuitPresentation;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "punchymoves.client.PlayerPoseState", remap = false)
abstract class WingsuitYawExtractWitnessMixin {
    @Inject(method = "extract(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/client/model/PlayerModel;F)V", at = @At("HEAD"), require = 1)
    private void before(AbstractClientPlayer actor, PlayerModel<?> model, float partialTick, CallbackInfo callback) { ClientWingsuitPresentation.yawSource("state-extract-before", actor, this, partialTick, null); }
    @Inject(method = "extract(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/client/model/PlayerModel;F)V", at = @At("RETURN"), require = 1)
    private void after(AbstractClientPlayer actor, PlayerModel<?> model, float partialTick, CallbackInfo callback) { ClientWingsuitPresentation.yawSource("state-extract-after", actor, this, partialTick, null); }
}
