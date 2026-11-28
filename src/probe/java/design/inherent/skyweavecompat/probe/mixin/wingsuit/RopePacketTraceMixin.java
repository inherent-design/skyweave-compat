/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.wingsuit;

import design.inherent.skyweavecompat.probe.RopeSessionProbe;
import dev.simulated_team.simulated.network.packets.RopeRidingPacket;
import foundry.veil.api.network.handler.ServerPacketContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=RopeRidingPacket.class,remap=false)
public abstract class RopePacketTraceMixin {
    @Inject(method="handle",at=@At("HEAD"),require=1,allow=1)
    private void skyweave$before(ServerPacketContext context,CallbackInfo ci){var packet=(RopeRidingPacket)(Object)this;RopeSessionProbe.packet(context.player(),packet.uuid(),packet.stop(),false);}
    @Inject(method="handle",at=@At("RETURN"),require=1,allow=1)
    private void skyweave$after(ServerPacketContext context,CallbackInfo ci){var packet=(RopeRidingPacket)(Object)this;RopeSessionProbe.packet(context.player(),packet.uuid(),packet.stop(),true);}
}
