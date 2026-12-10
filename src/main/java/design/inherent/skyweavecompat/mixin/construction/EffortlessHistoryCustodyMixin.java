package design.inherent.skyweavecompat.mixin.construction;

import design.inherent.skyweavecompat.construction.EffortlessHistoryCustody;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Refuse before the native handler pops history, mutates blocks, or consumes items. */
@Mixin(targets = "neoforge.nl.requios.effortlessbuilding.network.PacketHandler", remap = false)
abstract class EffortlessHistoryCustodyMixin {
    @Inject(method = "handleUndo", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private static void skyweave$undo(ServerPlayer player, CallbackInfo ci) {
        if (!EffortlessHistoryCustody.admit(player, false)) ci.cancel();
    }

    @Inject(method = "handleRedo", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private static void skyweave$redo(ServerPlayer player, CallbackInfo ci) {
        if (!EffortlessHistoryCustody.admit(player, true)) ci.cancel();
    }
}
