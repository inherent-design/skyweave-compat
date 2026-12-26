package design.inherent.skyweavecompat;

import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DhAdmissionTest {
    private static FeatureSettings only(Feature feature, boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var item : Feature.values()) values.put(item, false);
        values.put(feature, enabled);
        return new FeatureSettings(values);
    }

    @Test void stableWindowIsSeparateFromBuildPinAndRejectsPrereleaseAliases() {
        var contract = DependencyVersions.contract("distanthorizons", "3.4.0");
        for (var value : new String[]{"3.4.0", "3.4.1", "3.4.99", "3.5.0"}) assertTrue(contract.accepts(value), value);
        for (var value : new String[]{"3.3.3", "3.5.1", "3.5.0-beta.1", "3.4.0-dev.1", "3.4.0+mc1.21.1"})
            assertFalse(contract.accepts(value), value);
        assertEquals("3.4.0", contract.developedAgainst());
    }

    @Test void projectionBridgeIsIndependentOptionalClientOnlyAndCanBeDisabled() {
        var feature = Feature.SSRD_DH_PROJECTION;
        var mods = Map.of("ssrd", "1.8.8", "distanthorizons", "3.4.0");
        assertEquals(java.util.List.of("dh.SsrdProjectionMixin"), FeatureSelection.select(only(feature, true), mods, true).mixins(true));
        assertFalse(FeatureSelection.select(only(feature, true), mods, false).enabled(feature));
        assertFalse(FeatureSelection.select(only(feature, true), Map.of("distanthorizons", "3.4.0"), true).enabled(feature));
        var wrong = Map.of("ssrd", "1.8.8", "distanthorizons", "3.3.3");
        AdmissionAssertions.assertUnavailable(() -> FeatureSelection.select(only(feature, true), wrong, true));
        assertFalse(FeatureSelection.select(only(feature, false), wrong, true).enabled(feature));
    }
}
