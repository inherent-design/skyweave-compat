package design.inherent.skyweavecompat.mixin.dh;

import com.seibel.distanthorizons.core.jar.EPlatform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Native init disables these effects on macOS; its first preRender must also stop there. */
@Mixin(targets = "com.seibel.distanthorizons.common.render.openGl.generic.GlGenericObjectRenderer", remap = false)
abstract class GenericRendererPlatformMixin {
    @Inject(method = "preRender", at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/common/render/openGl/generic/GlGenericObjectRenderer;init()V",
            shift = At.Shift.AFTER), cancellable = true, require = 1)
    private void skyweave$unsupportedSetup(CallbackInfo ci) {
        if (EPlatform.get() == EPlatform.MACOS) ci.cancel();
    }

    @Inject(method = "postRender", at = @At("HEAD"), cancellable = true, require = 1)
    private void skyweave$unsupportedCleanup(CallbackInfo ci) {
        if (EPlatform.get() == EPlatform.MACOS) ci.cancel();
    }
}
