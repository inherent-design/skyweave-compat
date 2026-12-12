package design.inherent.skyweavecompat.fishing;

import static design.inherent.skyweavecompat.AdmissionAssertions.assertUnavailable;
import design.inherent.skyweavecompat.*;
import design.inherent.skyweavecompat.configuration.SettingsCatalog;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StarcatcherTeamAdmissionTest {
    private static FeatureSettings only(boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(Feature.FISHING_TEAM_CATCHES, enabled); return new FeatureSettings(values);
    }

    @Test void commonTeamRepairRequiresOnlyExactStarcatcherAndTeamsWithIndependentOffAndAbsence() {
        var feature = Feature.FISHING_TEAM_CATCHES;
        var providers = new HashMap<>(FeatureSelection.dependencies(feature));
        assertEquals(Set.of("starcatcher", "ftbteams"), providers.keySet());
        assertTrue(feature.defaultEnabled); assertNull(FeatureSelection.prerequisite(feature));
        assertEquals(SettingsCatalog.Group.FISHING, SettingsCatalog.group(feature));
        providers.put("handson_fishing", "unreviewed"); providers.put("tide", "unreviewed");
        for (boolean client : new boolean[]{false, true}) {
            var selected = FeatureSelection.select(only(true), providers, client);
            assertEquals(List.of("fishing.StarcatcherTeamCatchMixin"), selected.mixins(client));
            for (String provider : FeatureSelection.dependencies(feature).keySet()) {
                var absent = new HashMap<>(providers); absent.remove(provider);
                assertTrue(FeatureSelection.select(only(true), absent, client).mixins(client).isEmpty());
                var unsupported = new HashMap<>(providers); unsupported.put(provider, "unreviewed");
                assertUnavailable(() -> FeatureSelection.select(only(true), unsupported, client));
                assertTrue(FeatureSelection.select(only(false), unsupported, client).mixins(client).isEmpty());
            }
        }
    }
}
