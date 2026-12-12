package design.inherent.skyweavecompat;

import static design.inherent.skyweavecompat.AdmissionAssertions.assertUnavailable;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FwaSableAdmissionTest {
    private static FeatureSettings only(boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(Feature.FWA_SABLE_FRAMES, enabled);
        return new FeatureSettings(values);
    }
    @Test void exactClientProvidersAreIndependentOfAmendmentsAndExplicitOff() {
        var providers = FeatureSelection.dependencies(Feature.FWA_SABLE_FRAMES);
        assertTrue(Feature.FWA_SABLE_FRAMES.defaultEnabled);
        assertEquals(List.of("client.fwa.FwaSableFrameMixin"), FeatureSelection.select(only(true), providers, true).mixins(true));
        assertTrue(FeatureSelection.select(only(true), providers, false).mixins(false).isEmpty());
        for (var id : providers.keySet()) {
            var missing = new HashMap<>(providers); missing.remove(id);
            assertTrue(FeatureSelection.select(only(true), missing, true).mixins(true).isEmpty());
            var wrong = new HashMap<>(providers); wrong.put(id, "unqualified");
            assertUnavailable(() -> FeatureSelection.select(only(true), wrong, true));
            assertTrue(FeatureSelection.select(only(false), wrong, true).mixins(true).isEmpty());
            assertTrue(FeatureSelection.select(only(true), wrong, false).mixins(false).isEmpty());
        }
    }
}
