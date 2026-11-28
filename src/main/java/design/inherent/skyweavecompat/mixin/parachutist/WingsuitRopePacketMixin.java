/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import design.inherent.skyweavecompat.parachutist.RopeFlight;
import dev.simulated_team.simulated.network.packets.RopeRidingPacket;
import foundry.veil.api.network.handler.ServerPacketContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RopeRidingPacket.class, remap = false)
public abstract class WingsuitRopePacketMixin {
    @Inject(method = "handle", at = @At("RETURN"), require = 1, allow = 1)
    private void skyweave$nativeRopeReturned(ServerPacketContext context, CallbackInfo callback) {
        var packet = (RopeRidingPacket)(Object)this;
        RopeFlight.received(context.player(), packet.uuid(), packet.stop());
    }
}
