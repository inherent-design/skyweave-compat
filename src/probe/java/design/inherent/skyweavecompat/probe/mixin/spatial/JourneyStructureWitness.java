/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.spatial;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.probe.PrisonGenerationWatch;
import design.inherent.skyweavecompat.terrain.structure.StructurePlacementScope;
import java.util.function.Supplier;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.sathrek.sky_archipelago.worldgen.generator.structure.StructurePlacementPassContext;
import org.spongepowered.asm.mixin.Mixin;

/** Opt-in dedicated observation after structure variant admission. */
@Mixin(value = StructurePlacementScope.class, remap = false)
abstract class JourneyStructureWitness {
    @WrapMethod(method = "run", require = 1, allow = 1)
    private static Object prison$observePlacement(StructurePlacementPassContext pass,
            StructureSet.StructureSelectionEntry entry, Supplier<?> action, Operation<Object> original) {
        return PrisonGenerationWatch.placement(pass.chunkPos(), entry, () -> original.call(pass, entry, action));
    }
}
