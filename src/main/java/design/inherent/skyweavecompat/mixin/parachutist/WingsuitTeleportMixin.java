/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.parachutist.WingsuitLanding;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.RelativeMovement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class WingsuitTeleportMixin {
    @Shadow public ServerPlayer player;
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;doTick()V"), require = 1, allow = 1)
    private void skyweave$predictedPosition(ServerPlayer actor, Operation<Void> original) {
        var owner = (WingsuitLanding.Owner)actor;
        boolean previous = owner.skyweave$predictingPosition();
        owner.skyweave$predictingPosition(true);
        try { original.call(actor); }
        finally { owner.skyweave$predictingPosition(previous); }
    }

    @Inject(method = "teleport(DDDFFLjava/util/Set;)V", at = @At("HEAD"), require = 1, allow = 1)
    private void skyweave$retireForNativeCorrection(double x, double y, double z, float yaw, float pitch,
            Set<RelativeMovement> relative, CallbackInfo callback) {
        WingsuitLanding.retire(player);
    }
}
