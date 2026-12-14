package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.configuration.SettingsCatalog;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExposureLifecycleAdmissionTest {
    private FeatureSettings only(boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(Feature.EXPOSURE_SERVER_LIFECYCLE, enabled);
        return new FeatureSettings(values);
    }

    @Test void commonLifecycleHasIndependentAdmissionAndAnAuthoritativeOptOut() {
        var feature = Feature.EXPOSURE_SERVER_LIFECYCLE;
        var expected = List.of("exposure.ExposureServerAccessor", "exposure.ExposureRepositoryAccessor");
        assertTrue(feature.defaultEnabled);
        assertEquals(Map.of("exposure", "1.9.21"), FeatureSelection.dependencies(feature));
        assertEquals(SettingsCatalog.Group.EXPOSURE_STORAGE, SettingsCatalog.group(feature));
        for (boolean client : List.of(false, true)) {
            assertEquals(expected, FeatureSelection.select(only(true), Map.of("exposure", "1.9.21"), client).mixins(client));
            assertTrue(FeatureSelection.select(only(false), Map.of("exposure", "future"), client).mixins(client).isEmpty());
            assertTrue(FeatureSelection.select(only(true), Map.of(), client).mixins(client).isEmpty());
            AdmissionAssertions.assertUnavailable(() -> FeatureSelection.select(only(true), Map.of("exposure", "1.9.22"), client));
            AdmissionAssertions.assertUnavailable(() -> FeatureSelection.select(only(true), Map.of("exposure", "1.9.20"), client));
        }
    }
}
