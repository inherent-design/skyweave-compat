package design.inherent.skyweavecompat;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MaintenanceFeatureSelectionTest {
    private static FeatureSettings only(Feature feature) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var other : Feature.values()) values.put(other, other == feature);
        return new FeatureSettings(values);
    }
    @Test void previewBridgeHasNoCuriosPrerequisiteAndKeepsStableSodiumNative() {
        var feature = Feature.ACCESSORIES_SODIUM_PREVIEW;
        var mods = Map.of("accessories", "1.1.0-beta.54+1.21.1", "sodium", "0.8.14-beta.3+mc1.21.1");
        assertTrue(new FeatureSettings(Map.of()).enabled(feature));
        var active = FeatureSelection.select(only(feature), mods, true);
        assertTrue(active.enabled(feature)); assertNull(FeatureSelection.prerequisite(feature));
        assertEquals(List.of("accessories.AccessoriesSodiumWriterMixin"), active.mixins(true));
        var stable = FeatureSelection.select(only(feature), Map.of("accessories", mods.get("accessories"), "sodium", "0.8.13+mc1.21.1"), true);
        assertFalse(stable.enabled(feature)); assertEquals(FeatureSelection.InactiveKind.EXTERNAL, stable.reasons().get(feature).kind());
        assertTrue(FeatureSelection.select(only(feature), mods, false).mixins(false).isEmpty());
        var future = Map.of("accessories", "future", "sodium", "future");
        assertTrue(FeatureSelection.select(only(feature), future, false).mixins(false).isEmpty());
    }
    @Test void absentOffAndUnreviewedPreviewProvidersStayDistinct() {
        var feature = Feature.ACCESSORIES_SODIUM_PREVIEW;
        var mods = Map.of("accessories", "1.1.0-beta.54+1.21.1", "sodium", "0.8.14-beta.3+mc1.21.1");
        for (String id : mods.keySet()) {
            var missing = new HashMap<>(mods); missing.remove(id);
            assertTrue(FeatureSelection.select(only(feature), missing, true).mixins(true).isEmpty());
            var future = new HashMap<>(mods); future.put(id, "future");
            var off = new EnumMap<Feature, Boolean>(Feature.class);
            for (var f : Feature.values()) off.put(f, false);
            assertTrue(FeatureSelection.select(new FeatureSettings(off), future, true).mixins(true).isEmpty());
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), future, true));
        }
    }
    @Test void freeRepairsAreOptionalOnBothSidesWithoutChangingAnvilConfiguration() {
        var feature = Feature.EASY_ANVILS_FREE_REPAIRS;
        assertTrue(new FeatureSettings(Map.of()).enabled(feature));
        for (boolean client : new boolean[]{false, true}) {
            assertEquals(List.of("inventory.EasyAnvilsFreeRepairsMixin"), FeatureSelection.select(only(feature), Map.of("easyanvils", "21.1.0"), client).mixins(client));
            assertTrue(FeatureSelection.select(only(feature), Map.of(), client).mixins(client).isEmpty());
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), Map.of("easyanvils", "future"), client));
            var off = new EnumMap<Feature, Boolean>(Feature.class); for (var f : Feature.values()) off.put(f, false);
            assertTrue(FeatureSelection.select(new FeatureSettings(off), Map.of("easyanvils", "future"), client).mixins(client).isEmpty());
        }
    }
}
