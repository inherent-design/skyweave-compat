package design.inherent.skyweavecompat;

import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ParachutistFeatureSelectionTest {
    private static FeatureSettings only(Feature target, boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(target, enabled);
        return new FeatureSettings(values);
    }
    @Test void contentPolicyIsOptionalAndDoesNotSelectForeignHooks() {
        assertFalse(Feature.PARACHUTIST_RED_BULL.defaultEnabled);
        assertNull(FeatureSelection.prerequisite(Feature.PARACHUTIST_RED_BULL));
        for (boolean client : new boolean[]{false, true}) {
            var admitted = FeatureSelection.select(only(Feature.PARACHUTIST_RED_BULL, true), Map.of("parachutist", "1.1.0"), client);
            assertTrue(admitted.enabled(Feature.PARACHUTIST_RED_BULL));
            assertTrue(admitted.mixins(client).isEmpty());
            assertFalse(FeatureSelection.select(only(Feature.PARACHUTIST_RED_BULL, true), Map.of(), client).enabled(Feature.PARACHUTIST_RED_BULL));
            assertFalse(FeatureSelection.select(only(Feature.PARACHUTIST_RED_BULL, false), Map.of("parachutist", "future"), client).enabled(Feature.PARACHUTIST_RED_BULL));
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(Feature.PARACHUTIST_RED_BULL, true), Map.of("parachutist", "future"), client));
        }
    }

    @Test void dedicatedDeploymentIsClientOnlyAndDoesNotConstrainDisabledOrServerProviders() {
        var feature = Feature.PARACHUTIST_DEDICATED_DEPLOYMENT;
        assertFalse(feature.defaultEnabled);
        assertNull(FeatureSelection.prerequisite(feature));
        var admitted = FeatureSelection.select(only(feature, true), Map.of("parachutist", "1.1.0"), true);
        assertTrue(admitted.enabled(feature));
        assertEquals(java.util.List.of("client.parachutist.ParachutistDedicatedUseMixin"), admitted.mixins(true));
        assertTrue(admitted.mixins(false).isEmpty());
        assertFalse(FeatureSelection.select(only(feature, true), Map.of(), true).enabled(feature));
        assertFalse(FeatureSelection.select(only(feature, false), Map.of("parachutist", "future"), true).enabled(feature));
        assertFalse(FeatureSelection.select(only(feature, true), Map.of("parachutist", "future"), false).enabled(feature));
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature, true), Map.of("parachutist", "future"), true));
    }

    @Test void completeStartupCatalogStillFitsTheSelectedPublicLibrary() {
        var sections = java.util.Arrays.stream(Feature.values()).map(feature -> {
            var entry = design.inherent.skyweavecompat.configuration.SettingsCatalog.entry(feature);
            return new design.inherent.reform.presentation.FormCatalog.Section(
                    design.inherent.reform.definition.FieldPath.ROOT.field(feature.key), entry.labelKey(), feature.key, "");
        }).toList();
        assertEquals(128, sections.size());
        assertDoesNotThrow(() -> new design.inherent.reform.presentation.FormCatalog(sections));
    }
}
