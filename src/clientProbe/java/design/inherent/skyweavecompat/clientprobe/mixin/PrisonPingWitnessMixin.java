/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.PrisonPingWalk;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observe the local send request and receipt without decoding or cancelling either. */
@Mixin(Connection.class)
abstract class PrisonPingWitnessMixin {
    @Inject(method="send(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketSendListener;Z)V",
            at=@At("HEAD"), require=1, allow=1)
    private void prison$sending(Packet<?> packet, PacketSendListener listener, boolean flush, CallbackInfo ci) {
        PrisonPingWalk.sending((Connection)(Object)this, packet);
    }

    @Inject(method="channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
            at=@At("HEAD"), require=1, allow=1)
    private void prison$received(ChannelHandlerContext context, Packet<?> packet, CallbackInfo ci) {
        PrisonPingWalk.received((Connection)(Object)this, packet);
    }
}
