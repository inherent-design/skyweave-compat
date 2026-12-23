/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.spatial;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import design.inherent.skyweavecompat.probe.PrisonSpatialCosts;
import design.inherent.skyweaveprison.world.CourtNetwork;
import design.inherent.skyweaveprison.world.PrisonSpatialPlan;
import design.inherent.skyweaveprison.world.SpatialPrisonGenerator;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SpatialPrisonGenerator.class, remap = false)
abstract class SpatialCostWitness {
    // Time only cache misses in the real generator. The survey also constructs
    // independent oracle districts, which must never enter this distribution.
    @WrapOperation(method = "district", require = 1, allow = 1, at = @At(value = "INVOKE",
            target = "Ldesign/inherent/skyweaveprison/world/CourtNetwork;plan(II)"
                    + "Ldesign/inherent/skyweaveprison/world/CourtNetwork$District;"))
    private CourtNetwork.District prison$plan(CourtNetwork owner, int x, int z, Operation<CourtNetwork.District> original) {
        var sample = PrisonSpatialCosts.begin("plan", x, z);
        CourtNetwork.District result = null;
        try {
            result = original.call(owner, x, z);
            return result;
        } finally {
            sample.finish(result != null);
        }
    }

    @WrapOperation(method = "fillFromNoise", require = 1, allow = 1, at = @At(value = "INVOKE",
            target = "Ldesign/inherent/skyweaveprison/world/PrisonSpatialPlan;emitChunk(II"
                    + "Ldesign/inherent/skyweaveprison/world/PrisonSpatialPlan$Sink;)V"))
    private void prison$emit(PrisonSpatialPlan plan, int x, int z, PrisonSpatialPlan.Sink sink,
            Operation<Void> original, @Local(argsOnly = true) ChunkAccess chunk) {
        var pos = chunk.getPos();
        var sample = PrisonSpatialCosts.begin("emit", pos.x, pos.z);
        boolean success = false;
        try {
            original.call(plan, x, z, sink);
            success = true;
        } finally {
            sample.finish(success);
        }
    }
}
