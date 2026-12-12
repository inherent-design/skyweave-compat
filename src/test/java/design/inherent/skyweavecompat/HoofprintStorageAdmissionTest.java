package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.configuration.SettingsCatalog;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HoofprintStorageAdmissionTest {
    private static FeatureSettings only(boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(Feature.HOOFPRINT_STORAGE, enabled); return new FeatureSettings(values);
    }

    @Test void registryRepairIsIndependentPhysicalClientOnlyAndHonorsAbsenceOffAndVersions() {
        var feature = Feature.HOOFPRINT_STORAGE;
        var providers = FeatureSelection.dependencies(feature);
        assertTrue(feature.defaultEnabled);
        assertNull(FeatureSelection.prerequisite(feature));
        assertEquals(SettingsCatalog.Group.HOOFPRINT, SettingsCatalog.group(feature));
        var selected = FeatureSelection.select(only(true), providers, true);
        assertEquals(List.of("client.HoofprintStorageMixin"), selected.mixins(true));
        assertFalse(selected.enabled(Feature.HOOFPRINT_ZOOM));
        assertTrue(FeatureSelection.select(only(true), providers, false).mixins(false).isEmpty());
        for (String provider : providers.keySet()) {
            var absent = new HashMap<>(providers); absent.remove(provider);
            assertTrue(FeatureSelection.select(only(true), absent, true).mixins(true).isEmpty());
            var unsupported = new HashMap<>(providers); unsupported.put(provider, "unsupported");
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(true), unsupported, true));
            assertTrue(FeatureSelection.select(only(false), unsupported, true).mixins(true).isEmpty());
            assertTrue(FeatureSelection.select(only(true), unsupported, false).mixins(false).isEmpty());
        }
        var published = new HashMap<>(providers);
        published.put("hoofprint", "1.3.0+1.21"); published.put("surveyor", "1.2.4+1.21");
        assertTrue(FeatureSelection.select(only(true), published, true).enabled(feature));
    }
}
