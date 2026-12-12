package design.inherent.skyweavecompat;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UpdatedDependencyAdmissionTest {
    private static FeatureSettings on(Feature... enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        for (var feature : enabled) values.put(feature, true);
        return new FeatureSettings(values);
    }

    @Test void actualUpdatedPresentationMetadataAdmitsReviewedIndependentUnits() {
        var mods = new HashMap<>(Map.of("fwa", "1.3.10-patch.1", "amendments", "1.21-2.3.6",
                "moonlight", "1.21.1-3.9.5", "subtle_effects", "1.15.3", "touch_n_motion", "1.0.5",
                "sable", "2.0.6", "sablecompanion", "1.6.0", "minecraft", "1.21.1", "neoforge", "21.1.265"));
        var settings = on(Feature.FWA_CAULDRONS, Feature.FWA_JUKEBOXES, Feature.SUBTLE_CAULDRON_PARTICLES,
                Feature.TOUCH_CAULDRONS, Feature.AMENDMENTS_DYE_HEAT, Feature.FWA_SABLE_FRAMES);
        var actual = FeatureSelection.select(settings, mods, true);
        assertEquals(Set.of(Feature.FWA_CAULDRONS, Feature.FWA_JUKEBOXES, Feature.SUBTLE_CAULDRON_PARTICLES,
                Feature.TOUCH_CAULDRONS, Feature.AMENDMENTS_DYE_HEAT, Feature.FWA_SABLE_FRAMES), actual.active());
        var server = FeatureSelection.select(settings, mods, false);
        assertEquals(Set.of(Feature.AMENDMENTS_DYE_HEAT), server.active());
        assertTrue(server.mixins(false).stream().noneMatch(name -> name.startsWith("client.")));
    }

    @Test void unknownFwaDeactivatesWholeDependentUnitBeforeHooksButKeepsUnrelatedHeatRepair() {
        var mods = new HashMap<>(Map.of("fwa", "unreviewed", "amendments", "1.21-2.3.6",
                "moonlight", "1.21.1-3.9.5", "subtle_effects", "1.15.3", "minecraft", "1.21.1", "neoforge", "21.1.265"));
        var requested = on(Feature.FWA_CAULDRONS, Feature.SUBTLE_CAULDRON_PARTICLES, Feature.AMENDMENTS_DYE_HEAT);
        var actual = FeatureSelection.select(requested, mods, true);
        assertEquals(Set.of(Feature.AMENDMENTS_DYE_HEAT), actual.active());
        assertEquals(FeatureSelection.InactiveKind.INCOMPATIBLE, actual.reasons().get(Feature.FWA_CAULDRONS).kind());
        assertEquals(FeatureSelection.InactiveKind.PREREQUISITE, actual.reasons().get(Feature.SUBTLE_CAULDRON_PARTICLES).kind());
        assertEquals(FeatureSelection.select(on(Feature.AMENDMENTS_DYE_HEAT), mods, true).mixins(true), actual.mixins(true));
        assertTrue(requested.enabled(Feature.FWA_CAULDRONS), "do not rewrite the saved request");
        assertTrue(actual.describe(Feature.FWA_CAULDRONS).contains("installed unreviewed"));
    }

    @Test void literalHof114AndSc44KeepFishRepairIndependentAndSc5IsNotAdmitted() {
        var mods = new HashMap<>(Map.of("handson_fishing", "1.1.4", "starcatcher", "4.4-NEOFORGE-1.21.1", "tide", "2.1.1"));
        var requested = on(Feature.FISHING_SPECIES, Feature.FISHING_POPULATIONS, Feature.FISHING_TIDE_VOID, Feature.FISHING_MEASUREMENTS);
        var selected = FeatureSelection.select(requested, mods, false);
        assertEquals(Set.of(Feature.FISHING_SPECIES, Feature.FISHING_POPULATIONS, Feature.FISHING_TIDE_VOID, Feature.FISHING_MEASUREMENTS), selected.active());
        assertTrue(selected.mixins(false).stream().noneMatch(name -> name.startsWith("client.")));
        mods.put("starcatcher", "5.0-NEOFORGE-1.21.1");
        var unavailable = FeatureSelection.select(requested, mods, false);
        assertEquals(Set.of(Feature.FISHING_TIDE_VOID), unavailable.active());
        assertEquals(FeatureSelection.InactiveKind.INCOMPATIBLE, unavailable.reasons().get(Feature.FISHING_POPULATIONS).kind());
        // This is Compat selection only; it cannot repair HOF's own obsolete SC5 calls.
    }

    @Test void diegesisTimerFeatureKeepsOffAbsenceSidesAndUnknownBetasIndependent() {
        var requested = on(Feature.DIEGESIS_EMF_SCAN);
        var mods = new HashMap<>(Map.of("diegesis", "1.0.0-beta.25", "minecraft", "1.21.1"));
        assertEquals(java.util.List.of("client.DiegesisEmfScanMixin"), FeatureSelection.select(requested, mods, true).mixins(true));
        assertTrue(FeatureSelection.select(on(), mods, true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(requested, mods, false).mixins(false).isEmpty());
        mods.remove("diegesis");
        assertTrue(FeatureSelection.select(requested, mods, true).mixins(true).isEmpty());
        for (String beta : new String[]{"1.0.0-beta.23", "1.0.0-beta.26", "future"}) {
            mods.put("diegesis", beta);
            var unavailable = FeatureSelection.select(requested, mods, true);
            assertTrue(unavailable.mixins(true).isEmpty());
            assertEquals(FeatureSelection.InactiveKind.INCOMPATIBLE, unavailable.reasons().get(Feature.DIEGESIS_EMF_SCAN).kind());
        }
    }

    @Test void mandatoryPlatformAndUnreviewedCriticalRendererStillRefuse() {
        var installed = new HashMap<String, String>();
        DependencyVersions.base().forEach((id, contract) -> installed.put(id, contract.developedAgainst()));
        installed.put("minecraft", "future");
        assertThrows(IllegalStateException.class, () -> DependencyVersions.requireBase(installed));
        var renderer = new HashMap<>(FeatureSelection.dependencies(Feature.FRAMEBUFFER));
        renderer.put("veil", "unreviewed");
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(on(Feature.FRAMEBUFFER), renderer, true));
    }
}
