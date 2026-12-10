package design.inherent.skyweavecompat.probe.mixin.construction;

import design.inherent.skyweavecompat.probe.ConstructionTcpWitness;
import dev.tazer.clutternomore.network.ChangeShape;
import dev.tazer.clutternomore.network.ClutterNoMorePayload;
import dev.tazer.clutternomore.network.PacketType;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Read the actual decoded dispatcher before a rejected native ChangeShape can return. */
@Mixin(targets = "dev.tazer.clutternomore.neoforge.ClutterNoMoreNeoForge", remap = false)
abstract class CnmTcpEntryWitnessMixin {
    @Inject(method = "lambda$register$0", at = @At("HEAD"), require = 1, allow = 1)
    private static void received(PacketType<?> type, ClutterNoMorePayload<?> payload, IPayloadContext context, CallbackInfo ci) {
        if (payload.value() instanceof ChangeShape)
            ConstructionTcpWitness.received("native-cnm-playToServer-dispatch-before-original-shape-handle", context.flow(), context.player());
    }
}
