package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.clientprobe.ClientRendererUniformProbe;
import net.irisshaders.iris.gl.uniform.IntUniform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Observe the actual Iris upload and its GPU readback after the original call returns. */
@Mixin(value = IntUniform.class, remap = false)
abstract class RendererUniformUploadMixin {
    @WrapOperation(method = "updateValue", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;glUniform1i(II)V"))
    private void probe$upload(int location, int value, Operation<Void> original) {
        original.call(location, value);
        ClientRendererUniformProbe.upload(location, value, this.getClass().getName());
    }
}
