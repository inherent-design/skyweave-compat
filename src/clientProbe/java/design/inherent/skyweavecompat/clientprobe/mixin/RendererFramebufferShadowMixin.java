package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ClientVeilFramebufferProbe;
import net.irisshaders.iris.shadows.ShadowRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observe a real Iris shadow pass after its original viewport setup; never change pass flags. */
@Mixin(value = ShadowRenderer.class, remap = false)
abstract class RendererFramebufferShadowMixin {
    @Inject(method = "renderShadows(Lnet/irisshaders/iris/mixin/LevelRendererAccessor;Lnet/minecraft/client/Camera;)V", at = @At("HEAD"))
    private void probe$entry(CallbackInfo callback) { ClientVeilFramebufferProbe.shadowEntry(); }

    @Inject(method = "renderShadows(Lnet/irisshaders/iris/mixin/LevelRendererAccessor;Lnet/minecraft/client/Camera;)V",
            at = @At(value = "INVOKE", target = "Lnet/irisshaders/iris/shadows/ShadowRenderer;setupShadowViewport()V", shift = At.Shift.AFTER))
    private void probe$viewport(CallbackInfo callback) { ClientVeilFramebufferProbe.shadowViewport(); }
}
