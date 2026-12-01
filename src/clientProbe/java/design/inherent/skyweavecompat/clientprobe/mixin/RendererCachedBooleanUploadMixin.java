package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.clientprobe.ClientRendererUniformProbe;
import net.irisshaders.iris.uniforms.custom.cached.BooleanCachedUniform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Observe the original cached boolean writer without replacing its value or GL call. */
@Mixin(value = BooleanCachedUniform.class, remap = false)
abstract class RendererCachedBooleanUploadMixin {
    @WrapOperation(method = "push", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL21;glUniform1i(II)V"))
    private void probe$upload(int location, int value, Operation<Void> original) {
        original.call(location, value);
        ClientRendererUniformProbe.upload(location, value, this.getClass().getName());
    }
}
