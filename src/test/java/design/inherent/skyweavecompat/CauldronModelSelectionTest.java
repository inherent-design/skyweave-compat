/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat;

import static design.inherent.skyweavecompat.AdmissionAssertions.assertUnavailable;
import static org.junit.jupiter.api.Assertions.*;
import java.util.EnumMap;
import java.util.HashMap;
import org.junit.jupiter.api.Test;

class CauldronModelSelectionTest {
    private static FeatureSettings settings(boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(Feature.AMENDMENTS_CAULDRON_MODELS, enabled);
        return new FeatureSettings(values);
    }
    @Test void optionalClientModelRepairIsIndependentOfFwaAndOtherAnimationSwitches() {
        var feature = Feature.AMENDMENTS_CAULDRON_MODELS;
        var mods = new HashMap<>(FeatureSelection.dependencies(feature));
        mods.put("fwa", "unqualified-version");
        var selected = FeatureSelection.select(settings(true), mods, true);
        assertTrue(selected.enabled(feature)); assertFalse(feature.defaultEnabled);
        assertNull(FeatureSelection.prerequisite(feature));
        assertEquals(java.util.List.of("client.fwa.CauldronModelLoadingMixin"), selected.mixins(true));
        assertEquals(design.inherent.skyweavecompat.configuration.SettingsCatalog.Group.AMENDMENTS,
                design.inherent.skyweavecompat.configuration.SettingsCatalog.group(feature));
        assertFalse(selected.enabled(Feature.FWA_CAULDRONS));
        assertTrue(FeatureSelection.select(settings(true), mods, false).mixins(false).isEmpty());
    }
    @Test void missingFutureAndExplicitFalseUseTheExistingAdmissionRules() {
        var mods = new HashMap<>(FeatureSelection.dependencies(Feature.AMENDMENTS_CAULDRON_MODELS));
        for (var provider : mods.keySet()) {
            var absent = new HashMap<>(mods); absent.remove(provider);
            assertTrue(FeatureSelection.select(settings(true), absent, true).mixins(true).isEmpty());
            var future = new HashMap<>(mods); future.put(provider, "999");
            assertUnavailable(() -> FeatureSelection.select(settings(true), future, true));
            assertTrue(FeatureSelection.select(settings(false), future, true).mixins(true).isEmpty());
            assertTrue(FeatureSelection.select(settings(true), future, false).mixins(false).isEmpty());
        }
    }
}
