package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ClientRendererUniformProbe;
import net.irisshaders.iris.pipeline.programs.ExtendedShader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observe actual native program application; no uniforms, values, or rendering state are changed. */
@Mixin(value = ExtendedShader.class, remap = false)
abstract class RendererEnvironmentApplyMixin {
    @Inject(method = "apply", at = @At("TAIL"))
    private void probe$environment(CallbackInfo callback) { ClientRendererUniformProbe.appliedEnvironment(); }
}
