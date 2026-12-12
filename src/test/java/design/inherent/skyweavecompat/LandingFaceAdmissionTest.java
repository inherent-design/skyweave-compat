package design.inherent.skyweavecompat;

import static design.inherent.skyweavecompat.AdmissionAssertions.assertUnavailable;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LandingFaceAdmissionTest {
    @Test void clientAndExactNestedProviderGateBothHooksTogether() {
        assertAdmission(Feature.MOVES_LANDING_FACE,
                List.of("client.face.LandingFaceCuesAccess", "client.face.LandingFaceObserverMixin"));
    }

    @Test void wingsuitCoverageHasIndependentExactClientAdmission() {
        assertAdmission(Feature.WINGSUIT_SKIN_COVERAGE,
                List.of("client.WingsuitOuterClothesMixin", "client.WingsuitVoxelClothesMixin"));
    }

    @Test void skinLayers1120UsesOnlyTheReviewedWingsuitHookAlias() {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(Feature.WINGSUIT_SKIN_COVERAGE, true);
        var on = new FeatureSettings(values);
        values.put(Feature.WINGSUIT_SKIN_COVERAGE, false);
        var off = new FeatureSettings(values);
        var mods = new HashMap<>(Map.of("minecraft", "1.21.1", "parachutist", "1.1.0", "skinlayers3d", "1.12.0"));
        assertEquals(List.of("client.WingsuitOuterClothesMixin", "client.WingsuitVoxelClothesMixin"),
                FeatureSelection.select(on, mods, true).mixins(true));
        assertTrue(FeatureSelection.select(on, mods, false).mixins(false).isEmpty());
        mods.remove("skinlayers3d");
        assertTrue(FeatureSelection.select(on, mods, true).mixins(true).isEmpty());
        for (String unreviewed : List.of("1.11.5", "1.12.1", "1.13.0", "1.12.0-beta.1")) {
            mods.put("skinlayers3d", unreviewed);
            assertUnavailable(() -> FeatureSelection.select(on, mods, true));
            assertTrue(FeatureSelection.select(off, mods, true).mixins(true).isEmpty());
            assertTrue(FeatureSelection.select(on, mods, false).mixins(false).isEmpty());
        }
        assertFalse(DependencyVersions.contract("skinlayers3d", "1.11.4").accepts("1.12.0"));
    }

    private static void assertAdmission(Feature feature, List<String> hooks) {
        var providers = FeatureSelection.dependencies(feature);
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var candidate : Feature.values()) values.put(candidate, false);
        values.put(feature, true);
        var on = new FeatureSettings(values);
        values.put(feature, false);
        var off = new FeatureSettings(values);
        assertTrue(feature.defaultEnabled);
        assertEquals(hooks, FeatureSelection.select(on, providers, true).mixins(true));
        assertTrue(FeatureSelection.select(on, providers, false).mixins(false).isEmpty());
        for (var id : providers.keySet()) {
            var missing = new HashMap<>(providers); missing.remove(id);
            assertTrue(FeatureSelection.select(on, missing, true).mixins(true).isEmpty());
            var wrong = new HashMap<>(providers); wrong.put(id, "unqualified");
            assertUnavailable(() -> FeatureSelection.select(on, wrong, true));
            assertTrue(FeatureSelection.select(off, wrong, true).mixins(true).isEmpty());
            assertTrue(FeatureSelection.select(on, wrong, false).mixins(false).isEmpty());
        }
    }
}
