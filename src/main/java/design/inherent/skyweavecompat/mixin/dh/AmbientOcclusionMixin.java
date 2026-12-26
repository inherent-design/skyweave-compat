package design.inherent.skyweavecompat.mixin.dh;

import design.inherent.skyweavecompat.rendering.AmbientOcclusion;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(targets = "com.seibel.distanthorizons.common.render.openGl.glObject.shader.GlShader", remap = false)
abstract class AmbientOcclusionMixin {
    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/lwjgl/ILWJGLService;glShaderSourceSafe(ILjava/lang/CharSequence;)V"),
            index = 1, require = 1)
    private CharSequence skyweave$standardDerivatives(CharSequence source) {
        return AmbientOcclusion.source(source, GL11.glGetString(GL11.GL_VERSION));
    }
}
