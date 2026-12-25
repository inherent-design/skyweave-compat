package design.inherent.skyweavecompat.mixin.client;

import design.inherent.skyweavecompat.client.flashback.RecordingRecoveryControls;
import net.neoforged.neoforge.client.ClientCommandHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** NeoForge otherwise forwards unknown client commands, including obsolete local recovery IDs. */
@Mixin(value = ClientCommandHandler.class, remap = false)
abstract class RecordingPrivacyMixin {
    @Inject(method = "runCommand", at = @At("HEAD"), cancellable = true)
    private static void skyweave$rejectRetired(String input, CallbackInfoReturnable<Boolean> result) {
        if (RecordingRecoveryControls.rejectRetired(input)) result.setReturnValue(true);
    }
}
