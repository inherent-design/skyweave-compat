/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client;

import design.inherent.skyweavecompat.client.input.BetterCombatMiningUse;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
abstract class BetterCombatResetProvenanceMixin {
    @Inject(method = "resetAttackStrengthTicker", at = @At("HEAD"), require = 1, allow = 1)
    private void skyweave$resetOrigin(CallbackInfo callback) { BetterCombatMiningUse.nativeReset((Player) (Object) this); }
}
