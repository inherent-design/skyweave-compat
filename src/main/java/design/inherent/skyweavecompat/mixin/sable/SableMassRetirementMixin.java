/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.sable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import design.inherent.skyweavecompat.sable.TransferRetirement;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.plot.ServerLevelPlot;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keep the native invalid-mass rule and callbacks; postpone them until copying/clearing ends. */
@Mixin(value = SubLevelPhysicsSystem.class, remap = false)
abstract class SableMassRetirementMixin {
    @WrapOperation(method = "updateMassDataFromBlockChange", at = @At(value = "INVOKE",
            target = "Ldev/ryanhcode/sable/sublevel/plot/ServerLevelPlot;destroyAllBlocks()V"), require = 1, allow = 1)
    private void skyweave$finishClearingBeforeDrops(ServerLevelPlot plot, Operation<Void> original,
            @Local ServerSubLevel body) {
        if (!TransferRetirement.destruction(body, () -> !body.isRemoved() && body.getSelfMassTracker().isInvalid(),
                () -> original.call(plot))) original.call(plot);
    }

    @WrapOperation(method = "updateMassDataFromBlockChange", at = @At(value = "INVOKE",
            target = "Ldev/ryanhcode/sable/sublevel/ServerSubLevel;markRemoved()V"), require = 1, allow = 1)
    private void skyweave$finishTransferBeforeRemoval(ServerSubLevel body, Operation<Void> original) {
        if (!TransferRetirement.removal(body, () -> !body.isRemoved() && body.getSelfMassTracker().isInvalid(),
                () -> original.call(body))) original.call(body);
    }
}
