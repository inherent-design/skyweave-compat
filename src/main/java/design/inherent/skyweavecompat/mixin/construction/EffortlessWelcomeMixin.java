package design.inherent.skyweavecompat.mixin.construction;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Stop only the greeting, before its per-world shown-player ledger can be changed. */
@Pseudo
@Mixin(targets = "neoforge.nl.requios.effortlessbuilding.config.WelcomeMessageStorage", remap = false)
abstract class EffortlessWelcomeMixin {
    @Inject(method = "showIfNeeded", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private static void welcome(CallbackInfo callback) { callback.cancel(); }
}
