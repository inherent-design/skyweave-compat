package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ConstructionPacketWitness;
import dev.tazer.clutternomore.network.ChangeShape;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ChangeShape.class, remap = false)
public abstract class ConstructionShapePacketWitnessMixin {
    @Inject(method = "handle", at = @At("HEAD"))
    private static void skyweave$observe(ChangeShape packet, ServerPlayer player, CallbackInfo callback) {
        ConstructionPacketWitness.received(packet, player.getUUID());
    }
}
