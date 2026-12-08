package design.inherent.skyweavecompat.mixin.recovery;

import design.inherent.skyweavecompat.recovery.GraveInventorySync;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class GraveInventoryPacketMixin {
    @ModifyVariable(method = "send(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketSendListener;)V",
            at = @At("HEAD"), argsOnly = true)
    private Packet<?> skyweave$publishRestorationTogether(Packet<?> packet) {
        return GraveInventorySync.bundle(this, packet);
    }
}
