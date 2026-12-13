/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.diggydwarff.parachutist.ParachuteState;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.parachutist.ResponsiveDeployment;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keep the native supporting-collision test; scope the ground exception to eligibility queries. */
@Mixin(value = ParachuteState.class, remap = false)
abstract class ResponsiveGroundMixin {
    @WrapOperation(method = "landed", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;onGround()Z"), require = 1, allow = 1)
    private static boolean skyweave$groundQuery(Player player, Operation<Boolean> original) {
        return original.call(player) && !ResponsiveDeployment.queryingGround(player);
    }
}
