package design.inherent.skyweavecompat;

import static design.inherent.skyweavecompat.AdmissionAssertions.assertUnavailable;
import design.inherent.skyweavecompat.configuration.SettingsCatalog;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DoughGestureAdmissionTest {
    private static FeatureSettings only(boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(Feature.COOKERY_DOUGH_GESTURES, enabled);
        return new FeatureSettings(values);
    }

    @Test void independentExactClientContractDoesNotSelectPackageOrNativeActionHooks() {
        var feature = Feature.COOKERY_DOUGH_GESTURES;
        var providers = FeatureSelection.dependencies(feature);
        assertEquals(Map.of("punchy", "3.2c", "punchy_moves", "1.1",
                "kaleidoscope_cookery", "1.7.0-neoforge+mc1.21.1"), providers);
        assertTrue(feature.defaultEnabled);
        assertNull(FeatureSelection.prerequisite(feature));
        assertEquals(SettingsCatalog.Group.PLAYER_ANIMATION, SettingsCatalog.group(feature));
        var selected = FeatureSelection.select(only(true), providers, true);
        assertEquals(Set.of(feature), selected.active());
        assertTrue(selected.mixins(true).isEmpty());
        assertFalse(selected.enabled(Feature.CREATE_PACKAGE_GESTURES));
    }

    @Test void absentOffAndDedicatedServerRemainIndependentOfForeignVersions() {
        var feature = Feature.COOKERY_DOUGH_GESTURES;
        var providers = FeatureSelection.dependencies(feature);
        for (String provider : providers.keySet()) {
            var absent = new HashMap<>(providers);
            absent.remove(provider);
            assertFalse(FeatureSelection.select(only(true), absent, true).enabled(feature));
            for (String version : List.of("unknown", "3.2b", "3.2d", "1.0.9b", "1.2", "1.7.1-neoforge+mc1.21.1")) {
                var wrong = new HashMap<>(providers);
                wrong.put(provider, version);
                assertUnavailable(() -> FeatureSelection.select(only(true), wrong, true));
                assertFalse(FeatureSelection.select(only(false), wrong, true).enabled(feature));
                assertFalse(FeatureSelection.select(only(true), wrong, false).enabled(feature));
            }
        }
        assertTrue(FeatureSelection.select(only(true), Map.of(), false).mixins(false).isEmpty());
    }
}
