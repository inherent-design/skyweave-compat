/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.diggydwarff.parachutist.ParachuteState;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.parachutist.ResponsiveDeployment;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Independent input adaptation; native canopy setter, movement and safety owners remain unchanged. */
@Mixin(value = ParachuteState.class, remap = false)
abstract class ResponsiveDeploymentMixin {
    @WrapMethod(method = "toggle")
    private static void skyweave$responsiveToggle(ServerPlayer player, Operation<Void> original) {
        ResponsiveDeployment.toggle(player, original);
    }
    @ModifyExpressionValue(method = "toggle", at = @At(value = "FIELD",
            target = "Lnet/minecraft/server/level/ServerPlayer;fallDistance:F"), require = 1, allow = 1)
    private static float skyweave$airborneEligibility(float original) {
        // Change only this eligibility read, never the actor's fall distance or physics.
        return 1.0F;
    }
    @WrapOperation(method = "invalidEnvironment", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;onGround()Z"), require = 1, allow = 1)
    private static boolean skyweave$groundQuery(Player player, Operation<Boolean> original) {
        return original.call(player) && !ResponsiveDeployment.queryingGround(player);
    }
    @Inject(method = "reset", at = @At("HEAD"), require = 1, allow = 1)
    private static void skyweave$clearRequest(ServerPlayer player, CallbackInfo callback) { ResponsiveDeployment.clear(player); }
}
