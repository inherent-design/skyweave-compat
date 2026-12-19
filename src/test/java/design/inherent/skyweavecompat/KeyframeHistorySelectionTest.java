/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat;

import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class KeyframeHistorySelectionTest {
    private static final Feature HISTORY = Feature.FLASHBACK_KEYFRAME_HISTORY;
    private static final Map<String, String> PROVIDERS = Map.of(
            "flashback", "0.39.10", "flashback_neoforge_fixed", "1.0.21");

    private static FeatureSettings settings(boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(HISTORY, enabled);
        return new FeatureSettings(values);
    }

    @Test void historyUsesOnlyItsOwnNativeClientProviders() {
        assertTrue(new FeatureSettings(Map.of()).enabled(HISTORY));
        var selected = FeatureSelection.select(settings(true), PROVIDERS, true);
        assertTrue(selected.enabled(HISTORY));
        assertEquals(java.util.List.of("flashback.KeyframeHistoryMixin"), selected.mixins(true));
        assertFalse(selected.enabled(Feature.FLASHBACK_SOUND_RECORDING));
        assertNull(FeatureSelection.prerequisite(HISTORY));
        assertEquals(design.inherent.skyweavecompat.configuration.SettingsCatalog.Group.FLASHBACK,
                design.inherent.skyweavecompat.configuration.SettingsCatalog.group(HISTORY));
    }

    @Test void absentProvidersAndDedicatedSideSelectNoHistoryTarget() {
        for (var providers : java.util.List.of(Map.<String, String>of(),
                Map.of("flashback", "0.39.10"), Map.of("flashback_neoforge_fixed", "1.0.21"))) {
            var selected = FeatureSelection.select(settings(true), providers, true);
            assertFalse(selected.enabled(HISTORY));
            assertEquals(FeatureSelection.InactiveKind.MISSING, selected.reasons().get(HISTORY).kind());
            assertTrue(selected.mixins(true).isEmpty());
        }
        assertTrue(FeatureSelection.select(settings(true), PROVIDERS, false).mixins(false).isEmpty());
    }

    @Test void optOutDoesNotConstrainOldOrUnknownProviders() {
        for (String bridge : java.util.List.of("1.0.19", "future")) {
            var providers = Map.of("flashback", "future", "flashback_neoforge_fixed", bridge);
            var selected = FeatureSelection.select(settings(false), providers, true);
            assertTrue(selected.mixins(true).isEmpty());
            assertEquals(FeatureSelection.InactiveKind.DISABLED, selected.reasons().get(HISTORY).kind());
        }
    }

    @Test void activeHistoryRefusesUnqualifiedVersions() {
        for (String bridge : java.util.List.of("1.0.20", "future"))
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(settings(true),
                    Map.of("flashback", "0.39.10", "flashback_neoforge_fixed", bridge), true));
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(settings(true),
                Map.of("flashback", "future", "flashback_neoforge_fixed", "1.0.21"), true));
    }

    @Test void qualifiedNativeBridgesOwnHistoryWithNoDuplicateHook() {
        for (String bridge : java.util.List.of("1.0.19", "1.0.26")) {
            var selected = FeatureSelection.select(settings(true),
                    Map.of("flashback", "0.39.10", "flashback_neoforge_fixed", bridge), true);
            assertFalse(selected.enabled(HISTORY));
            assertEquals(FeatureSelection.InactiveKind.EXTERNAL, selected.reasons().get(HISTORY).kind());
            assertTrue(selected.mixins(true).isEmpty());
            assertTrue(selected.describe(HISTORY).contains(bridge));
            assertTrue(selected.reasons().get(HISTORY).details().getFirst().contains(bridge));
        }
    }

    @Test void affectedBridgeStillSelectsRepairAndUnknownSuccessorsDoNotClaimNativeFix() {
        var selected = FeatureSelection.select(settings(true),
                Map.of("flashback", "0.39.10", "flashback_neoforge_fixed", "1.0.24"), true);
        assertTrue(selected.enabled(HISTORY));
        assertEquals(java.util.List.of("flashback.KeyframeHistoryMixin"), selected.mixins(true));
        for (String bridge : java.util.List.of("1.0.25", "1.0.27", "1.0.26-beta.1", "future"))
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(settings(true),
                    Map.of("flashback", "0.39.10", "flashback_neoforge_fixed", bridge), true));
        assertTrue(FeatureSelection.select(settings(true),
                Map.of("flashback", "0.39.10", "flashback_neoforge_fixed", "1.0.26"), false).mixins(false).isEmpty());
    }
}
