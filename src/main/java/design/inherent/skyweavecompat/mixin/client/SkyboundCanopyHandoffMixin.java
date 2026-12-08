/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client;

import com.diggydwarff.parachutist.ParachuteState;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.yyon.grapplinghook.client.GrappleModClient;
import com.yyon.grapplinghook.client.physics.controller.AirFrictionPhysicsController;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Reuse the native air-override opt-out; its rocket/first-tick checks and retirement remain upstream. */
@Mixin(value = AirFrictionPhysicsController.class, remap = false)
abstract class SkyboundCanopyHandoffMixin {
    @ModifyExpressionValue(method = "lambda$updatePlayerPos$0", at = @At(value = "INVOKE",
            target = "Lcom/yyon/grapplinghook/config/GrappleModCommonConfig;shouldOverrideMovementInAir()Z"),
            require = 1, allow = 1)
    private static boolean skyweave$canopyOwnsAir(boolean original) {
        if (!original) return false;
        var player = Minecraft.getInstance().player;
        if (player == null || !ParachuteState.deployed(player) || ParachuteState.invalidEnvironment(player)
                || ParachuteState.equipped(player).isEmpty()) return original;
        var controller = GrappleModClient.get().getClientControllerManager().getController(player.getId());
        // This static native predicate belongs only to the current local AirFriction update.
        // Never retire attached hook controllers or affect a stale player/world owner.
        return !(controller instanceof AirFrictionPhysicsController && controller.isControllerActive()
                && controller.holder == player && controller.world == player.level());
    }
}
