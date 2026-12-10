package design.inherent.skyweavecompat.probe.mixin.construction;

import design.inherent.skyweavecompat.probe.ConstructionTcpWitness;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Read the decoded native dispatcher before any early return inside the original packet handler. */
@Mixin(targets = "io.github.mortuusars.mortaar.neoforge.event.NeoForgeCommonEvents", remap = false)
abstract class ChalkTcpEntryWitnessMixin {
    @Inject(method = "lambda$registerPackets$1(Lio/github/mortuusars/mortaar/network/packet/Packet;Lnet/neoforged/neoforge/network/handling/IPayloadContext;)V", at = @At("HEAD"), require = 1, allow = 1)
    private static void construction$received(@Coerce Object payload, IPayloadContext context, CallbackInfo callback) {
        if (payload.getClass().getName().equals("io.github.mortuusars.chalk.network.packet.serverbound.DrawMarkServerboundPacket"))
            ConstructionTcpWitness.received(context.flow(), context.player());
    }
}
