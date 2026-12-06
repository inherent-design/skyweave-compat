package design.inherent.skyweavecompat.clientprobe.mixin;

import com.mojang.blaze3d.vertex.VertexFormat;
import design.inherent.skyweavecompat.clientprobe.ClientAccessoriesPreviewProbe;
import org.lwjgl.system.MemoryStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "io.wispforest.accessories.client.MPOATVConstructingVertexConsumer", remap = false, priority = 800)
abstract class AccessoriesPreviewVertexWitnessMixin {
    @Inject(method = "push", at = @At("HEAD"), require = 1)
    private void observe(MemoryStack stack, long pointer, int count, VertexFormat format, CallbackInfo ci) {
        ClientAccessoriesPreviewProbe.vertices += count;
    }
}
