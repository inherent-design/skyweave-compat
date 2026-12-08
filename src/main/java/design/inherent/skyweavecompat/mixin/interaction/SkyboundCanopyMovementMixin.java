/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.interaction;

import com.diggydwarff.parachutist.ParachuteState;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.yyon.grapplinghook.network.serverbound.PlayerMovementC2SPayload;
import com.yyon.grapplinghook.util.Vec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Keep native position/authority checks; a live canopy owns velocity and fall accounting. */
@Mixin(value = PlayerMovementC2SPayload.class, remap = false)
abstract class SkyboundCanopyMovementMixin {
    @WrapOperation(method = "lambda$process$0", at = @At(value = "INVOKE",
            target = "Lcom/yyon/grapplinghook/util/Vec;applyAsMotionTo(Lnet/minecraft/world/entity/Entity;)V"),
            require = 1, allow = 1)
    private void skyweave$canopyVelocity(Vec motion, Entity actor, Operation<Void> original) {
        if (!(actor instanceof ServerPlayer player) || !skyweave$canopyOwnsFall(player)) original.call(motion, actor);
    }

    @WrapOperation(method = "lambda$process$0", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/server/level/ServerPlayer;fallDistance:F"), require = 2, allow = 2)
    private void skyweave$nativeFallAccounting(ServerPlayer player, float value, Operation<Void> original) {
        if (!skyweave$canopyOwnsFall(player)) original.call(player, value);
    }

    @Unique private static boolean skyweave$canopyOwnsFall(ServerPlayer player) {
        // Ground is deliberately not a veto here: the accepted canopy must survive its
        // own landing transaction until native Parachutist closes it. No state is retained.
        // Inflation still uses native fall tracking/protection; these hooks never zero it.
        return ParachuteState.deployed(player) && !ParachuteState.equipped(player).isEmpty()
                && player.isAlive() && !player.isSpectator() && !player.isPassenger()
                && !player.isInWaterOrBubble() && !player.isInLava() && !player.onClimbable()
                && !player.getAbilities().flying && !player.isFallFlying();
    }
}
