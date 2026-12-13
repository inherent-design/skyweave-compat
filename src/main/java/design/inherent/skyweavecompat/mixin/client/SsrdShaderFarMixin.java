package design.inherent.skyweavecompat.mixin.client;

import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The active construct-distance scope already owns far values and exceptional restoration. */
@Mixin(targets = "net.ranold.ssrd.client.ShaderFar", remap = false)
abstract class SsrdShaderFarMixin {
    @Inject(method = "lift", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private static void skyweave$nativeFarOwner(ShaderInstance shader, CallbackInfoReturnable<Integer> callback) {
        // Selected only for SSRD 2.1.1 with our distance adapter active. Returning its
        // native no-location sentinel prevents a second writer and its later restore.
        callback.setReturnValue(-1);
    }
}
