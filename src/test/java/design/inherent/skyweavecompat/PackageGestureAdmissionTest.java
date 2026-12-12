package design.inherent.skyweavecompat;

import static design.inherent.skyweavecompat.AdmissionAssertions.assertUnavailable;
import design.inherent.skyweavecompat.configuration.SettingsCatalog;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PackageGestureAdmissionTest {
    private static FeatureSettings only(boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(Feature.CREATE_PACKAGE_GESTURES, enabled);
        return new FeatureSettings(values);
    }

    @Test void exactNativeOwnerIsOptionalIndependentAndClientOnly() {
        var feature = Feature.CREATE_PACKAGE_GESTURES;
        var providers = FeatureSelection.dependencies(feature);
        assertEquals(Map.of("punchy", "3.2c", "punchy_moves", "1.1", "create", "6.0.10"), providers);
        assertTrue(feature.defaultEnabled);
        assertNull(FeatureSelection.prerequisite(feature));
        assertEquals(SettingsCatalog.Group.PLAYER_ANIMATION, SettingsCatalog.group(feature));
        assertTrue(FeatureSelection.select(only(true), providers, true).enabled(feature));
        assertFalse(FeatureSelection.select(only(true), providers, false).enabled(feature));
        assertFalse(FeatureSelection.select(only(false), providers, true).enabled(feature));
        // API/resource registration needs no item-action or animation state-machine mixin.
        assertTrue(FeatureSelection.select(only(true), providers, true).mixins(true).isEmpty());
    }

    @Test void absenceOptOutAndServerDoNotImposeForeignVersionContracts() {
        var feature = Feature.CREATE_PACKAGE_GESTURES;
        var providers = FeatureSelection.dependencies(feature);
        for (String provider : providers.keySet()) {
            var absent = new HashMap<>(providers);
            absent.remove(provider);
            assertFalse(FeatureSelection.select(only(true), absent, true).enabled(feature));
            for (String version : List.of("unknown", "3.2b", "1.0.9b", "6.0.11")) {
                var wrong = new HashMap<>(providers);
                wrong.put(provider, version);
                assertUnavailable(() -> FeatureSelection.select(only(true), wrong, true));
                assertFalse(FeatureSelection.select(only(false), wrong, true).enabled(feature));
                assertFalse(FeatureSelection.select(only(true), wrong, false).enabled(feature));
            }
        }
    }
}
