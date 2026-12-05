package design.inherent.skyweavecompat.mixin.dh;

import com.seibel.distanthorizons.api.enums.config.EDhApiDepthDirection;
import com.seibel.distanthorizons.api.enums.config.EDhApiDepthRange;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.AbstractDhApiRenderDefinition;
import com.seibel.distanthorizons.api.objects.math.DhApiMat4f;
import com.seibel.distanthorizons.core.util.math.DhMat4f;
import design.inherent.skyweavecompat.rendering.SsrdProjection;
import net.ranold.ssrd.SSRDState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** SSRD 1.8.8's old two-argument hook is not selected on DH 3.4. */
@Mixin(targets = "com.seibel.distanthorizons.core.util.RenderUtil", remap = false)
abstract class SsrdProjectionMixin {
    @Inject(method = "setDhProjectionMatrix", at = @At("HEAD"), cancellable = true, require = 1)
    private static void skyweave$projection(DhApiMat4f target, DhApiMat4f original,
            AbstractDhApiRenderDefinition definition, CallbackInfo ci) {
        var level = SSRDState.LEVEL_PROJ_MATRIX;
        if (level == null) target.set(original);
        else target.set(new DhMat4f(SsrdProjection.match(level, SSRDState.PURE_PROJ_MATRIX,
                definition.getDepthDirection() == EDhApiDepthDirection.REVERSE_Z,
                definition.getDepthRange() == EDhApiDepthRange.NEG_ONE_TO_POS_ONE)));
        ci.cancel();
    }
}
