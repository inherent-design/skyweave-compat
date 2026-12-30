package design.inherent.skyweavecompat.mixin.dh;

import com.llamalad7.mixinextras.sugar.Local;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGenerationStep;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import com.seibel.distanthorizons.core.dataObjects.render.ColumnRenderSource;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import com.seibel.distanthorizons.core.util.RenderDataPointUtil;
import design.inherent.skyweavecompat.rendering.CoverageCarrier;
import design.inherent.skyweavecompat.rendering.CoverageColumns;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Observe the native conversion while its pooled full/source columns are still owned by this worker. */
@Mixin(targets = "com.seibel.distanthorizons.core.dataObjects.transformers.FullDataToRenderDataTransformer", remap = false)
abstract class CoverageTransformMixin {
    @Inject(method = "transformFullDataToRenderSource", at = @At("RETURN"), require = 1)
    private static void skyweave$observe(CallbackInfoReturnable<ColumnRenderSource> ci,
            @Local(argsOnly = true) FullDataSourceV2 full,
            @Local(argsOnly = true) com.seibel.distanthorizons.api.interfaces.render.renderDef.AbstractDhApiRenderDefinition definition) {
        var render = ci.getReturnValue();
        if (render == null) return;
        // 3.4.0 stores full sections. Newer sources retain only a native neighboring border.
        var window = render instanceof CoverageWindowAccess bounds
                ? new design.inherent.skyweavecompat.rendering.CoverageWindow(bounds.skyweave$minX(), bounds.skyweave$maxX(), bounds.skyweave$minZ(), bounds.skyweave$maxZ())
                : new design.inherent.skyweavecompat.rendering.CoverageWindow(0, CoverageColumns.WIDTH, 0, CoverageColumns.WIDTH);
        long incomplete = 0L;
        byte[] states = new byte[CoverageColumns.WIDTH * CoverageColumns.WIDTH];
        for (int x = window.minX(); x < window.maxX(); x++) for (int z = window.minZ(); z < window.maxZ(); z++) {
            int index = FullDataSourceV2.relativePosToIndex(x, z);
            // Native parent downsampling retains the minimum child generation step. Upsampled/missing
            // columns do not acquire complete coverage merely because a proxy datapoint exists.
            byte step = full.columnGenerationSteps.getByte(index);
            if (step < EDhApiWorldGenerationStep.NOISE.value)
                incomplete |= 1L << design.inherent.skyweavecompat.rendering.CoverageBands.cell(x, z);
            if (step < EDhApiWorldGenerationStep.TERRAIN.value) continue;
            long point = render.maxVerticalSliceCount > 0 ? render.getDataPoint(x, z, 0) : 0;
            int renderIndex = x * CoverageColumns.WIDTH + z;
            if (RenderDataPointUtil.doesDataPointExist(point) && !RenderDataPointUtil.hasZeroHeight(point))
                states[renderIndex] = (byte) CoverageColumns.State.READY.ordinal();
            else if (RenderDataPointUtil.doesDataPointExist(render.voidRenderDataContainer.getLong(window.index(x, z))))
                states[renderIndex] = (byte) CoverageColumns.State.EMPTY.ordinal();
        }
        ((CoverageCarrier) render).skyweave$coverage(new CoverageColumns(render.pos,
                DhSectionPos.getMinCornerBlockX(render.pos), DhSectionPos.getMinCornerBlockZ(render.pos),
                DhSectionPos.getBlockWidth(render.pos) / CoverageColumns.WIDTH, states, incomplete).withDefinition(definition));
    }
}
