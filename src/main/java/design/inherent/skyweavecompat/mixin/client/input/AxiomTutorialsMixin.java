package design.inherent.skyweavecompat.mixin.client.input;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Do not start tutorial stages or mark them completed. Actual editing remains native. */
@Pseudo
@Mixin(targets = "com.moulberry.axiom.editor.tutorial.Tutorial", remap = false)
abstract class AxiomTutorialsMixin {
    @Inject(method = "initiateIfNotCompleted", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void tutorial(CallbackInfo callback) { callback.cancel(); }
}
