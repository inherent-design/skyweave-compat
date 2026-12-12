package design.inherent.skyweavecompat;

import static design.inherent.skyweavecompat.AdmissionAssertions.assertUnavailable;
import design.inherent.skyweavecompat.configuration.SettingsCatalog;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExposureSelfieAdmissionTest {
    private static FeatureSettings only(boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(Feature.MOVES_EXPOSURE_SELFIE, enabled);
        return new FeatureSettings(values);
    }

    @Test void originalSelfieCallbackIsAnIndependentExactClientOnlyBridge() {
        var feature = Feature.MOVES_EXPOSURE_SELFIE;
        var providers = FeatureSelection.dependencies(feature);
        assertEquals(Map.of("punchy_moves", "1.1", "exposure", "1.9.21"), providers);
        assertTrue(feature.defaultEnabled);
        assertNull(FeatureSelection.prerequisite(feature));
        assertEquals(SettingsCatalog.Group.PLAYER_ANIMATION, SettingsCatalog.group(feature));
        assertEquals(List.of("client.ExposureSelfiePoseMixin"), FeatureSelection.select(only(true), providers, true).mixins(true));
        assertTrue(FeatureSelection.select(only(true), providers, false).mixins(false).isEmpty());
        assertTrue(FeatureSelection.select(only(false), providers, true).mixins(true).isEmpty());
        for (var provider : providers.keySet()) {
            var absent = new HashMap<>(providers); absent.remove(provider);
            assertTrue(FeatureSelection.select(only(true), absent, true).mixins(true).isEmpty());
            for (var version : List.of("unknown", "1.0.9b", "1.1.1", "1.9.20", "1.9.22")) {
                var changed = new HashMap<>(providers); changed.put(provider, version);
                assertUnavailable(() -> FeatureSelection.select(only(true), changed, true));
                assertTrue(FeatureSelection.select(only(false), changed, true).mixins(true).isEmpty());
                assertTrue(FeatureSelection.select(only(true), changed, false).mixins(false).isEmpty());
            }
        }
    }
}
