package design.inherent.skyweavecompat.mixin.client.fwa;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.client.fwa.CauldronTransitions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = ClientPacketListener.class, remap = false)
abstract class CauldronPacketMixin {
    @WrapMethod(method = "handleBlockEntityData")
    private void skyweave$nativeDataReady(ClientboundBlockEntityDataPacket packet, Operation<Void> original) {
        var mc = Minecraft.getInstance();
        if (!mc.isSameThread()) { original.call(packet); return; }
        CauldronTransitions.packet(mc.level, packet.getPos(), () -> original.call(packet));
    }
}
