package design.inherent.skyweavecompat;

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
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(on, wrong, true));
            assertTrue(FeatureSelection.select(off, wrong, true).mixins(true).isEmpty());
            assertTrue(FeatureSelection.select(on, wrong, false).mixins(false).isEmpty());
        }
    }
}
