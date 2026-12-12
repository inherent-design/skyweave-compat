package design.inherent.skyweavecompat;

import static design.inherent.skyweavecompat.AdmissionAssertions.assertUnavailable;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PhysicalMeasurementSelectionTest {
    private static FeatureSettings only(boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, enabled && feature == Feature.FISHING_MEASUREMENTS);
        return new FeatureSettings(values);
    }
    @Test void optionalMeasurementPolicyNeedsNoPopulationFeatureAndKeepsTooltipsOffServers() {
        var feature = Feature.FISHING_MEASUREMENTS;var mods = FeatureSelection.dependencies(feature);
        assertTrue(new FeatureSettings(Map.of()).enabled(feature));
        for (boolean client : new boolean[]{true, false}) {
            var selected = FeatureSelection.select(only(true), mods, client);
            assertTrue(selected.enabled(feature));assertNull(FeatureSelection.prerequisite(feature));
            assertTrue(selected.mixins(client).contains("fishing.StarcatcherMeasurementsAccess"));
            assertEquals(client, selected.mixins(client).contains("client.StarcatcherPhysicalTooltipMixin"));
            assertFalse(selected.enabled(Feature.FISHING_POPULATIONS));
            for (String id : mods.keySet()) {
                var missing = new HashMap<>(mods);missing.remove(id);
                assertFalse(FeatureSelection.select(only(true), missing, client).enabled(feature));
                var future = new HashMap<>(mods);future.put(id, "future");
                assertUnavailable(() -> FeatureSelection.select(only(true), future, client));
                assertTrue(FeatureSelection.select(only(false), future, client).mixins(client).isEmpty());
            }
        }
    }
}
