package design.inherent.skyweavecompat.probe;

import java.util.*;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.*;

public final class PrisonSpatialProbePlugin implements IMixinConfigPlugin {
    @Override public List<String> getMixins() {
        if (Boolean.getBoolean("neighbors.probe.prisonActions.storageCreation"))
            return List.of("JourneyChunkView","JourneyStorageCreationWitness");
        if (!System.getProperty("neighbors.probe.prisonLifecycle","").isEmpty()) return List.of("JourneyLifecycleTicketWitness","JourneyLifecycleMoveWitness");
        if (Boolean.getBoolean("neighbors.probe.prisonJourney.landingCosts")
                && !System.getProperty("neighbors.probe.prisonJourney","").isEmpty())
            return landingWitnesses(false);
        if (!System.getProperty("neighbors.probe.prisonCold","").isEmpty()) return landingWitnesses(true);
        if (!System.getProperty("neighbors.probe.prisonSpatial","").isEmpty()) {
            if (Boolean.getBoolean("neighbors.probe.prisonSpatial.costs"))
                return List.of("SpatialNoiseWitness","SpatialCostWitness","SpatialLightWitness");
            return List.of("SpatialNoiseWitness");
        }
        if (Boolean.getBoolean("neighbors.probe.prisonJourney.arrivalTrace")
                && !System.getProperty("neighbors.probe.prisonJourney","").isEmpty()) {
            var hooks = new ArrayList<>(List.of("JourneyChunkView","JourneyGenerationWitness","JourneyStructureWitness",
                    "JourneyPlanWitness","JourneyPreviewRunner","JourneyPreviewSubmission"));
            if (Boolean.getBoolean("neighbors.probe.prisonJourney.sinks")) hooks.add("JourneySinkWitness");
            return hooks;
        }
        if (Boolean.getBoolean("neighbors.probe.prisonJourney.stageTrace")
                && !System.getProperty("neighbors.probe.prisonJourney","").isEmpty())
            return List.of("JourneyChunkView","JourneyGenerationWitness");
        if (!System.getProperty("neighbors.probe.prisonJourney","").isEmpty()
                || !System.getProperty("neighbors.probe.prisonDiscovery","").isEmpty()
                || !System.getProperty("neighbors.probe.prisonActions","").isEmpty()) return List.of("JourneyChunkView");
        return List.of();
    }
    private static List<String> landingWitnesses(boolean cold) {
        var hooks=new ArrayList<>(List.of("JourneyChunkView"));
        if(Boolean.getBoolean("neighbors.probe.prisonAsyncOwnership")) {
            hooks.add("JourneyAsyncLandingWitness");hooks.add("JourneyOwnershipWitness");
        } else hooks.add("JourneyLandingWitness");
        if(cold){hooks.add("JourneyGenerationWitness");hooks.add("JourneySpaceWitness");}
        return hooks;
    }
    @Override public void onLoad(String name) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String target,String name) { return true; }
    @Override public void acceptTargets(Set<String> own,Set<String> other) {}
    @Override public void preApply(String target,ClassNode node,String name,IMixinInfo info) {}
    @Override public void postApply(String target,ClassNode node,String name,IMixinInfo info) {}
}
