/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.parachutist.WingsuitLanding;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Player.class)
public abstract class WingsuitStartMixin {
    @WrapMethod(method = "tryToStartFallFlying", require = 1, allow = 1)
    private boolean skyweave$nativeStart(Operation<Boolean> original) {
        boolean accepted = original.call();
        if ((Object)this instanceof ServerPlayer player) WingsuitLanding.started(player, accepted);
        return accepted;
    }
}
