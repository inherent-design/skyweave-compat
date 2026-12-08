/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.wingsuit;

import com.yyon.grapplinghook.network.serverbound.PlayerMovementC2SPayload;
import design.inherent.skyweavecompat.probe.CanopySessionProbe;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=PlayerMovementC2SPayload.class,remap=false)
abstract class GrappleCanopyMovementTraceMixin {
    @Inject(method="lambda$process$0",at=@At("HEAD"),require=1,allow=1)
    private void before(ServerPlayer player,CallbackInfo ci) {
        CanopySessionProbe.grappleMovement(player,(PlayerMovementC2SPayload)(Object)this,false);
    }
    @Inject(method="lambda$process$0",at=@At("RETURN"),require=2,allow=2)
    private void after(ServerPlayer player,CallbackInfo ci) {
        CanopySessionProbe.grappleMovement(player,(PlayerMovementC2SPayload)(Object)this,true);
    }
}
