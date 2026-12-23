/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.spatial;

import design.inherent.skyweavecompat.probe.PrisonGenerationWatch;
import design.inherent.skyweavecompat.probe.PrisonPreviewRelease;
import design.inherent.skyweaveprison.world.LandingColumns.Column;
import design.inherent.skyweaveprison.world.LandingSearch.Prediction;
import design.inherent.skyweaveprison.world.MainIslands;
import java.util.concurrent.Executor;
import java.util.concurrent.Future;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Prediction.class, remap = false)
abstract class JourneyPreviewSubmission {
    @Inject(method = "submit", at = @At("RETURN"), require = 1, allow = 1)
    private static void prison$submitted(Executor worker, MainIslands.Surface surface, MainIslands.Main owner,
            Column column, boolean opening, CallbackInfoReturnable<Future<Prediction>> result) {
        if (result.getReturnValue() instanceof PrisonPreviewRelease.Source source)
            PrisonGenerationWatch.submitted(column.x(), column.z(), source.skyweave$previewRun());
    }
}
