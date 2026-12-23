/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.spatial;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.probe.PrisonGenerationWatch;
import design.inherent.skyweavecompat.terrain.structure.StructureDistribution;
import design.inherent.skyweavecompat.terrain.structure.StructureDistribution.Plan;
import design.inherent.skyweavecompat.terrain.structure.StructureFamily;
import design.inherent.skyweavecompat.terrain.structure.StructureSelection.Owner;
import org.sathrek.sky_archipelago.worldgen.generator.structure.StructurePlacementPassContext;
import org.spongepowered.asm.mixin.Mixin;

/** A request through one family can fit several earlier families, or wait for another writer. */
@Mixin(value = StructureDistribution.class, remap = false)
abstract class JourneyPlanWitness {
    private static final String ROOT = "Ldesign/inherent/skyweavecompat/terrain/structure/";

    @WrapMethod(method = "plan(" + ROOT + "StructureSelection$Owner;" + ROOT + "StructureFamily;)"
            + ROOT + "StructureDistribution$Plan;", require = 1, allow = 1)
    private Plan prison$request(Owner owner, StructureFamily through, Operation<Plan> original) {
        return PrisonGenerationWatch.planning(owner, through, false, () -> original.call(owner, through));
    }

    @WrapMethod(method = "extend", require = 1, allow = 1)
    private Plan prison$fit(Owner owner, StructurePlacementPassContext context, StructureFamily family,
            Plan previous, Operation<Plan> original) {
        return PrisonGenerationWatch.planning(owner, family, true,
                () -> original.call(owner, context, family, previous));
    }
}
