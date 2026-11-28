/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Give native climbing priority over wing start, movement, rendering, and timed wear. */
@Mixin(targets = "com.diggydwarff.parachutist.WingsuitState", remap = false)
public abstract class WingsuitClimbingMixin {
    @ModifyReturnValue(method = "canFly", at = @At("RETURN"), require = 1, allow = 1)
    private static boolean skyweave$climbingOwnsMovement(boolean original, Player player) {
        return original && !player.onClimbable();
    }
}
