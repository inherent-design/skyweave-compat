/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.wingsuit;

import design.inherent.skyweavecompat.probe.RopeSessionProbe;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Passive original command boundary; no movement, correction, or unrelated session observers. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class RopeFlightCommandTraceMixin {
    @Shadow public ServerPlayer player;
    @Inject(method="handlePlayerCommand",at=@At("HEAD"),require=1,allow=1)
    private void skyweave$before(ServerboundPlayerCommandPacket packet,CallbackInfo callback) {
        RopeSessionProbe.flightCommand(player,packet,false);
    }
    @Inject(method="handlePlayerCommand",at=@At("RETURN"),require=1)
    private void skyweave$after(ServerboundPlayerCommandPacket packet,CallbackInfo callback) {
        RopeSessionProbe.flightCommand(player,packet,true);
    }
}
