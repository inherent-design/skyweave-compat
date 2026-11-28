/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import design.inherent.skyweavecompat.parachutist.RopeFlight;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "com.diggydwarff.parachutist.WingsuitState", remap = false)
public abstract class WingsuitRopeEligibilityMixin {
    @ModifyReturnValue(method = "canFly", at = @At("RETURN"), require = 1, allow = 1)
    private static boolean skyweave$ropeOwnsMovement(boolean original, Player player) {
        return original && (!(player instanceof ServerPlayer server) || !RopeFlight.blocked(server));
    }
}
