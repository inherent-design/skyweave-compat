/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat;

import static design.inherent.skyweavecompat.AdmissionAssertions.assertUnavailable;
import static org.junit.jupiter.api.Assertions.*;
import design.inherent.skyweavecompat.configuration.SettingsCatalog;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.api.Test;

class DyeCauldronHeatSelectionTest {
    private static final Feature FEATURE = Feature.AMENDMENTS_DYE_HEAT;

    private static FeatureSettings settings(boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(FEATURE, enabled);
        return new FeatureSettings(values);
    }

    @Test void commonHeatRepairHasNoClientAnimationPrerequisite() {
        var mods = FeatureSelection.dependencies(FEATURE);
        assertFalse(FEATURE.defaultEnabled);
        assertFalse(FeatureSelection.clientOnly(FEATURE));
        assertNull(FeatureSelection.prerequisite(FEATURE));
        for (boolean client : List.of(false, true)) {
            var selected = FeatureSelection.select(settings(true), mods, client);
            assertTrue(selected.enabled(FEATURE));
            assertEquals(List.of("amendments.DyeCauldronHeatMixin"), selected.mixins(client));
            assertFalse(selected.enabled(Feature.FWA_CAULDRONS));
            assertFalse(selected.enabled(Feature.TOUCH_CAULDRONS));
        }
        assertEquals(SettingsCatalog.Task.MECHANISMS, SettingsCatalog.task(SettingsCatalog.group(FEATURE)));
        assertEquals(SettingsCatalog.Scope.CLIENT_AND_SERVER, SettingsCatalog.scope(FEATURE));
    }

    @Test void absenceAndOptOutSelectNoForeignTargetOnEitherPhysicalSide() {
        var mods = FeatureSelection.dependencies(FEATURE);
        for (boolean client : List.of(false, true)) for (var provider : mods.keySet()) {
            var absent = new HashMap<>(mods); absent.remove(provider);
            assertTrue(FeatureSelection.select(settings(true), absent, client).mixins(client).isEmpty());
            var future = new HashMap<>(mods); future.put(provider, "999-unqualified");
            assertUnavailable(() -> FeatureSelection.select(settings(true), future, client));
            assertTrue(FeatureSelection.select(settings(false), future, client).mixins(client).isEmpty());
        }
    }
}
