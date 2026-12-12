package design.inherent.skyweavecompat;

import static design.inherent.skyweavecompat.AdmissionAssertions.assertUnavailable;
import design.inherent.skyweavecompat.configuration.SettingsCatalog;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CookeryCarryAdmissionTest {
    private static FeatureSettings only(boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(Feature.MOVES_COOKERY_CARRY, enabled); return new FeatureSettings(values);
    }
    @Test void independentPassiveBridgeUsesActualLoaderVersionAndPhysicalClientOnly() {
        var feature = Feature.MOVES_COOKERY_CARRY; var providers = FeatureSelection.dependencies(feature);
        assertEquals(Map.of("punchy_moves", "1.1", "kaleidoscope_cookery", "1.7.0-neoforge+mc1.21.1"), providers);
        assertTrue(feature.defaultEnabled); assertNull(FeatureSelection.prerequisite(feature));
        assertEquals(SettingsCatalog.Group.PLAYER_ANIMATION, SettingsCatalog.group(feature));
        assertEquals(List.of("client.CookeryCarryPoseMixin"), FeatureSelection.select(only(true), providers, true).mixins(true));
        assertTrue(FeatureSelection.select(only(true), providers, false).mixins(false).isEmpty());
        for (String key : providers.keySet()) {
            var absent = new HashMap<>(providers); absent.remove(key);
            assertTrue(FeatureSelection.select(only(true), absent, true).mixins(true).isEmpty());
            for (String version : List.of("unknown", "1.0.9b", "1.1.1", "1.6.0-neoforge+mc1.21.1", "1.7.1-neoforge+mc1.21.1")) {
                var wrong = new HashMap<>(providers); wrong.put(key, version);
                assertUnavailable(() -> FeatureSelection.select(only(true), wrong, true));
                assertTrue(FeatureSelection.select(only(false), wrong, true).mixins(true).isEmpty());
                assertTrue(FeatureSelection.select(only(true), wrong, false).mixins(false).isEmpty());
            }
        }
    }
}
