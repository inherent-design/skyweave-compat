package design.inherent.skyweavecompat.clientprobe.mixin;

import com.mojang.blaze3d.shaders.Uniform;
import design.inherent.skyweavecompat.clientprobe.ClientRendererUniformProbe;
import java.util.Map;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Read the original linked program; neither the shader nor its uniform maps are changed. */
@Mixin(ShaderInstance.class)
abstract class RendererUniformLocationsMixin {
    @Shadow private int programId;
    @Shadow private String name;
    @Shadow public Map<String, Uniform> uniformMap;

    @Inject(method = "updateLocations", at = @At("TAIL"))
    private void probe$locations(CallbackInfo callback) {
        ClientRendererUniformProbe.locations(programId, name, this.getClass().getName(), uniformMap);
    }

    @Inject(method = "close", at = @At("TAIL"))
    private void probe$close(CallbackInfo callback) { ClientRendererUniformProbe.closed(programId); }
}
