/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.spatial;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.probe.PrisonPreviewRelease;
import java.util.concurrent.Future;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(targets = "design.inherent.skyweaveprison.world.LandingSearch$PreviewTask", remap = false)
abstract class JourneyPreviewRunner implements PrisonPreviewRelease.Source {
    @Unique private final PrisonPreviewRelease skyweave$run = new PrisonPreviewRelease();

    @Override public PrisonPreviewRelease skyweave$previewRun() {
        return skyweave$run;
    }

    @WrapMethod(method = "run", require = 1, allow = 1)
    private void prison$execution(Operation<Void> original) {
        skyweave$run.begin();
        try {
            skyweave$run.execute(() -> original.call());
        } finally {
            skyweave$run.end(((Future<?>)(Object)this).state());
        }
    }
}
