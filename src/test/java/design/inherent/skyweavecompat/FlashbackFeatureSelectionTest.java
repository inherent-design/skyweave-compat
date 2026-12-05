package design.inherent.skyweavecompat;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FlashbackFeatureSelectionTest {
    private static FeatureSettings only(boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(Feature.FLASHBACK_DH_LEVELS, enabled);
        return new FeatureSettings(values);
    }

    @Test void exactOptionalClientProvidersAreRequired() {
        var providers = Map.of("flashback", "0.39.10", "distanthorizons", "3.4.0");
        assertFalse(Feature.FLASHBACK_DH_LEVELS.defaultEnabled);
        assertEquals(List.of("flashback.ReplayLevelPublicationMixin", "flashback.ReplayLevelRetirementMixin"),
                FeatureSelection.select(only(true), providers, true).mixins(true));
        assertTrue(FeatureSelection.select(only(true), providers, false).mixins(false).isEmpty());
        for (var missing : List.of(Map.<String, String>of(), Map.of("flashback", "0.39.10"),
                Map.of("distanthorizons", "3.4.0"))) {
            assertFalse(FeatureSelection.select(only(true), missing, true).enabled(Feature.FLASHBACK_DH_LEVELS));
        }
    }

    @Test void optOutDoesNotConstrainUnknownProviders() {
        var future = Map.of("flashback", "future", "distanthorizons", "future");
        assertTrue(FeatureSelection.select(only(false), future, true).mixins(true).isEmpty());
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(true), future, true));
    }
}
