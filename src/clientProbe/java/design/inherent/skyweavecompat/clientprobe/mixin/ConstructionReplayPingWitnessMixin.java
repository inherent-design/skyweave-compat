package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ConstructionReplayConsumerWitness;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** RETURN follows native ensureRunningOnSameThread and the original Pong send. */
@Mixin(ClientCommonPacketListenerImpl.class)
abstract class ConstructionReplayPingWitnessMixin {
    @Inject(method = "handlePing", at = @At("RETURN"), require = 1, allow = 1)
    private void skyweave$originalPingReturned(ClientboundPingPacket packet, CallbackInfo ci) {
        ConstructionReplayConsumerWitness.pingReturned(packet.getId());
    }
}
