package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.clientprobe.ClientRendererUniformProbe;
import net.irisshaders.iris.uniforms.custom.cached.IntCachedUniform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Forward the original cached integer upload before observing its actual GPU value. */
@Mixin(value = IntCachedUniform.class, remap = false)
abstract class RendererCachedIntegerUploadMixin {
    @WrapOperation(method = "push", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL21;glUniform1i(II)V"))
    private void probe$upload(int location, int value, Operation<Void> original) {
        original.call(location, value);
        ClientRendererUniformProbe.upload(location, value, this.getClass().getName());
    }
}
