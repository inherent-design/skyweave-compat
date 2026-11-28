/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.diggydwarff.parachutist.WingsuitState;
import design.inherent.skyweavecompat.parachutist.WingsuitLanding;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = WingsuitState.class, remap = false)
public abstract class WingsuitMotionMixin {
    @Inject(method = "motion", at = @At("RETURN"), require = 1, allow = 1)
    private static void skyweave$nativeMotion(Player actor, CallbackInfoReturnable<Vec3> callback) {
        if (actor instanceof ServerPlayer player) WingsuitLanding.motion(player);
    }
}
