package design.inherent.skyweavecompat.mixin.dh;

import com.seibel.distanthorizons.core.level.IDhClientLevel;
import com.seibel.distanthorizons.core.render.QuadTree.LodRenderSection;
import design.inherent.skyweavecompat.rendering.CoverageBands;
import design.inherent.skyweavecompat.rendering.CoverageCarrier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** DH 3.5 checks a column count before retiring a visible parent. Keep its other guards and upload ownership. */
@Mixin(targets = "com.seibel.distanthorizons.core.render.QuadTree.LodRenderSection", remap = false)
abstract class CoverageParentMixin implements CoverageBands.Receiver {
    @Shadow @Final private IDhClientLevel clientLevel;

    @Inject(method = "coversParentTerrain", at = @At("RETURN"), cancellable = true, require = 1)
    private void skyweave$checkVisibleBands(LodRenderSection parent, CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ() || parent == null) return;
        var child = (LodRenderSection) (Object) this;
        var current = child.renderBufferContainer;
        var old = parent.renderBufferContainer;
        if (current == null || old == null) return;
        var sample = ((CoverageCarrier) current).skyweave$coverage();
        var previous = ((CoverageCarrier) old).skyweave$coverage();
        if (sample == null || previous == null || sample.section() != child.pos || previous.section() != parent.pos) return;
        if (sample.needsParent(previous, clientLevel, child.renderDataDirty || child.gpuUploadInProgress())
                && child.renderBufferContainer == current && parent.renderBufferContainer == old)
            result.setReturnValue(false);
    }
}
