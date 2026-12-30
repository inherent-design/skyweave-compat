package design.inherent.skyweavecompat.mixin.dh;

import design.inherent.skyweavecompat.rendering.IslandFog;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(targets = "com.seibel.distanthorizons.common.render.openGl.glObject.shader.GlShader", remap = false)
abstract class AirSourceMixin {
    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/lwjgl/ILWJGLService;glShaderSourceSafe(ILjava/lang/CharSequence;)V"),
            index = 1, require = 1)
    private CharSequence skyweave$fog(CharSequence source) {
        return IslandFog.adapt(source);
    }
}
