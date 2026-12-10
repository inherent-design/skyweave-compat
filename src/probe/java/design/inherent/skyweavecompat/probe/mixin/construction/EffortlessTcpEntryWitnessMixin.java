package design.inherent.skyweavecompat.probe.mixin.construction;

import design.inherent.skyweavecompat.probe.ConstructionTcpWitness;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observe the original enqueued dispatcher before optional history handlers can cancel. */
@Mixin(targets = "neoforge.nl.requios.effortlessbuilding.EffortlessBuilding", remap = false)
abstract class EffortlessTcpEntryWitnessMixin {
    @Inject(method = "lambda$new$3", at = @At("HEAD"), require = 1, allow = 1)
    private static void place(@Coerce Object packet, IPayloadContext context, CallbackInfo ci) {
        ConstructionTcpWitness.received("native-effortless-enqueued-place-dispatch", context.flow(), context.player());
    }
    @Inject(method = "lambda$new$7", at = @At("HEAD"), require = 1, allow = 1)
    private static void undo(IPayloadContext context, CallbackInfo ci) {
        ConstructionTcpWitness.received("native-effortless-enqueued-undo-dispatch", context.flow(), context.player());
    }
    @Inject(method = "lambda$new$9", at = @At("HEAD"), require = 1, allow = 1)
    private static void redo(IPayloadContext context, CallbackInfo ci) {
        ConstructionTcpWitness.received("native-effortless-enqueued-redo-dispatch", context.flow(), context.player());
    }
}
