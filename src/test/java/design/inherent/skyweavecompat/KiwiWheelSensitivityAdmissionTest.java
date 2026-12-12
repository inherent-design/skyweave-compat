package design.inherent.skyweavecompat;

import static design.inherent.skyweavecompat.AdmissionAssertions.assertUnavailable;
import design.inherent.skyweavecompat.configuration.SettingsCatalog;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class KiwiWheelSensitivityAdmissionTest {
    private static final Feature FEATURE = Feature.KIWI_WHEEL_SENSITIVITY_SAVE;

    private static FeatureSettings only(boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(FEATURE, enabled);
        return new FeatureSettings(values);
    }

    @Test void exactClientAdmissionSelectsOnlyNativeSaveAndGetterHooks() {
        var providers = FeatureSelection.dependencies(FEATURE);
        // The released NeoForge JAR reports its manifest version, including the loader suffix.
        assertEquals(Map.of("minecraft", "1.21.1", "kiwi", "15.8.7+neoforge"), providers);
        assertTrue(FEATURE.defaultEnabled);
        assertNull(FeatureSelection.prerequisite(FEATURE));
        assertEquals(SettingsCatalog.Group.COMPAT_INTERFACE, SettingsCatalog.group(FEATURE));
        var selected = FeatureSelection.select(only(true), providers, true);
        assertEquals(Set.of(FEATURE), selected.active());
        assertEquals(Set.of("client.input.KiwiOptionsSaveMixin", "client.input.KiwiWheelSensitivitySaveMixin"),
                new HashSet<>(selected.mixins(true)));
        assertTrue(FeatureSelection.select(only(true), providers, false).mixins(false).isEmpty());
    }

    @Test void missingOffAndServerDoNotSelectHooksOrConstrainForeignVersions() {
        var providers = FeatureSelection.dependencies(FEATURE);
        for (String provider : providers.keySet()) {
            var missing = new HashMap<>(providers);
            missing.remove(provider);
            assertFalse(FeatureSelection.select(only(true), missing, true).enabled(FEATURE));
            for (String version : List.of("unknown", "15.8.7", "15.8.7+fabric", "15.8.6+neoforge", "15.8.8+neoforge", "1.21.2")) {
                var wrong = new HashMap<>(providers);
                wrong.put(provider, version);
                assertUnavailable(() -> FeatureSelection.select(only(true), wrong, true));
                assertTrue(FeatureSelection.select(only(false), wrong, true).mixins(true).isEmpty());
                assertTrue(FeatureSelection.select(only(true), wrong, false).mixins(false).isEmpty());
            }
        }
        assertTrue(FeatureSelection.select(only(true), Map.of(), true).mixins(true).isEmpty());
    }
}
