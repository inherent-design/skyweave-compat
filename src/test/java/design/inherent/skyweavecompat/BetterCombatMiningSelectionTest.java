package design.inherent.skyweavecompat;

import static design.inherent.skyweavecompat.AdmissionAssertions.assertUnavailable;
import static org.junit.jupiter.api.Assertions.*;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BetterCombatMiningSelectionTest {
    @Test void independentOptionalClientFeatureHasExactAdmissionAndCompleteOptOut() {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var f : Feature.values()) if (f != Feature.BETTER_COMBAT_MINING_USE) values.put(f, false);
        var on = new FeatureSettings(values); var provider = Map.of("bettercombat", "2.4.0+1.21.1");
        assertEquals(3, FeatureSelection.select(on, provider, true).mixins(true).size());
        assertTrue(FeatureSelection.select(on, provider, false).mixins(false).isEmpty());
        assertTrue(FeatureSelection.select(on, Map.of(), true).mixins(true).isEmpty());
        assertUnavailable(() -> FeatureSelection.select(on, Map.of("bettercombat", "99"), true));
        values.put(Feature.BETTER_COMBAT_MINING_USE, false);
        assertTrue(FeatureSelection.select(new FeatureSettings(values), Map.of("bettercombat", "99"), true).mixins(true).isEmpty());
    }
}
