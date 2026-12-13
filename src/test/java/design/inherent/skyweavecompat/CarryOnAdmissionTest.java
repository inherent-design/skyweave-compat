/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat;

import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CarryOnAdmissionTest {
    private static FeatureSettings settings(boolean on) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(Feature.CARRYON_STACK_CUSTODY, on); values.put(Feature.CARRYON_PLAYER_PASSENGERS, on);
        return new FeatureSettings(values);
    }
    @Test void bothLogicalHostsSelectIndependentCommonRepairs() {
        for (boolean client : new boolean[]{false, true}) {
            var selected = FeatureSelection.select(settings(true), Map.of("carryon", "2.2.6", "minecraft", "1.21.1"), client);
            assertTrue(selected.enabled(Feature.CARRYON_STACK_CUSTODY)); assertTrue(selected.enabled(Feature.CARRYON_PLAYER_PASSENGERS));
            assertTrue(selected.mixins(client).contains("inventory.CarryOnStackCustodyMixin"));
            assertTrue(selected.mixins(client).contains("inventory.CarryOnPlayerPassengersMixin"));
        }
    }
    @Test void absenceOffAndNextFamilyKeepNativeFallbackWithoutForeignHooks() {
        for (var versions : java.util.List.of(Map.of("minecraft", "1.21.1"), Map.of("carryon", "2.3.0", "minecraft", "1.21.1"),
                Map.of("carryon", "2.2.6", "minecraft", "1.21.2"), Map.of("carryon", "2.2.7-beta.1", "minecraft", "1.21.1"))) {
            var requested = settings(true);
            var selected = FeatureSelection.select(requested, versions, false);
            assertFalse(selected.enabled(Feature.CARRYON_STACK_CUSTODY)); assertFalse(selected.enabled(Feature.CARRYON_PLAYER_PASSENGERS));
            assertFalse(selected.mixins(false).stream().anyMatch(name -> name.contains("CarryOn")));
            assertTrue(requested.enabled(Feature.CARRYON_STACK_CUSTODY));
        }
        var off = FeatureSelection.select(settings(false), Map.of("carryon", "999.0", "minecraft", "1.21.1"), true);
        assertFalse(off.mixins(true).stream().anyMatch(name -> name.contains("CarryOn")));
        assertEquals(FeatureSelection.InactiveKind.DISABLED, off.reasons().get(Feature.CARRYON_PLAYER_PASSENGERS).kind());
    }
    @Test void stableTrackingApiCanAttemptPatchesWithoutWideningPrivateCustodyTransaction() {
        var requested = settings(true);
        var selected = FeatureSelection.select(requested, Map.of("carryon", "2.2.99", "minecraft", "1.21.1"), false);
        assertTrue(selected.enabled(Feature.CARRYON_PLAYER_PASSENGERS));
        assertFalse(selected.enabled(Feature.CARRYON_STACK_CUSTODY));
        assertEquals(FeatureSelection.InactiveKind.INCOMPATIBLE, selected.reasons().get(Feature.CARRYON_STACK_CUSTODY).kind());
        assertTrue(requested.enabled(Feature.CARRYON_STACK_CUSTODY));
    }
    @Test void withdrawingOneRepairDoesNotWithdrawTheOther() {
        for (var feature : java.util.List.of(Feature.CARRYON_STACK_CUSTODY, Feature.CARRYON_PLAYER_PASSENGERS)) {
            var values = new EnumMap<Feature,Boolean>(settings(true).values()); values.put(feature, false);
            var selected = FeatureSelection.select(new FeatureSettings(values), Map.of("carryon", "2.2.6", "minecraft", "1.21.1"), false);
            assertFalse(selected.enabled(feature));
            assertTrue(selected.enabled(feature == Feature.CARRYON_STACK_CUSTODY ? Feature.CARRYON_PLAYER_PASSENGERS : Feature.CARRYON_STACK_CUSTODY));
        }
    }
}
