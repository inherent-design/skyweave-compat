package design.inherent.skyweavecompat.mixin.dh;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.seibel.distanthorizons.common.render.openGl.glObject.shader.GlShaderProgram;
import design.inherent.skyweavecompat.climate.RegionalWeather;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL20;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** NeoForge selects its loader-specific renderer in the dual-loader distribution. */
@Mixin(targets = "com.seibel.distanthorizons.common.render.openGl.postProcessing.fog.GlDhFogShader_neoforge", remap = false)
abstract class AirUniformMixin {
    @Unique private int skyweave$air = -1;
    @Unique private int skyweave$near = -1;

    @ModifyExpressionValue(method = "onInit", at = @At(value = "NEW",
            target = "Lcom/seibel/distanthorizons/common/render/openGl/glObject/shader/GlShaderProgram;"), require = 1)
    private GlShaderProgram skyweave$location(GlShaderProgram program) {
        skyweave$air = program.tryGetUniformLocation("uSkyweaveAir");
        skyweave$near = program.tryGetUniformLocation("uSkyweaveNear");
        return program;
    }

    @Inject(method = "onApplyUniforms", at = @At("RETURN"), require = 1)
    private void skyweave$supply(CallbackInfo callback) {
        if (skyweave$air < 0 || skyweave$near < 0) return;
        var air = RegionalWeather.air();
        float distance = Minecraft.getInstance().gameRenderer.getRenderDistance();
        GL20.glUniform1f(skyweave$near, Math.max(96F, distance * 1.55F));
        GL20.glUniform3f(skyweave$air, (float) air.x, (float) air.y, (float) air.z);
    }
}
