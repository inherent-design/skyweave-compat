/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat;

import java.io.StringReader;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RefurbishedFeatureSelectionTest {
    private static FeatureSettings only(boolean enabled) {
        var settings = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) settings.put(feature, false);
        settings.put(Feature.REFURBISHED_CONTENT_POLICY, enabled);
        return new FeatureSettings(settings);
    }
    @Test void policyDefaultsOnAndPreservesExplicitOff() throws Exception {
        assertTrue(FeatureSettings.read(new StringReader("")).enabled(Feature.REFURBISHED_CONTENT_POLICY));
        assertTrue(FeatureSettings.read(new StringReader("refurbished_furniture.content_policy=true"))
                .enabled(Feature.REFURBISHED_CONTENT_POLICY));
        assertFalse(FeatureSettings.read(new StringReader("refurbished_furniture.content_policy=false"))
                .enabled(Feature.REFURBISHED_CONTENT_POLICY));
    }
    @Test void absenceOffSidesAndUnsupportedPrivateTargetsRemainDistinct() {
        for (boolean client : new boolean[]{false, true}) {
            assertTrue(FeatureSelection.select(only(true), Map.of(), client).mixins(client).isEmpty());
            assertTrue(FeatureSelection.select(only(false), Map.of("refurbished_furniture", "future"), client).mixins(client).isEmpty());
            var selected = FeatureSelection.select(only(true), Map.of("refurbished_furniture", "1.0.22"), client);
            assertTrue(selected.enabled(Feature.REFURBISHED_CONTENT_POLICY));
            assertEquals(5, selected.mixins(client).size());
            assertTrue(selected.mixins(client).stream().allMatch(name -> name.startsWith("inventory.Refurbished")));
            for (String version : java.util.List.of("1.0.21", "1.0.23", "1.0.22-beta.1", "2.0", "unknown")) {
                var inactive = FeatureSelection.select(only(true), Map.of("refurbished_furniture", version), client);
                assertTrue(inactive.mixins(client).isEmpty());
                assertEquals(FeatureSelection.InactiveKind.INCOMPATIBLE,
                        inactive.reasons().get(Feature.REFURBISHED_CONTENT_POLICY).kind());
            }
        }
    }
}
