package design.inherent.skyweavecompat;

import static org.junit.jupiter.api.Assertions.*;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ResponsiveDeploymentSelectionTest {
    @Test void disablingOnlyResponsivePolicyRetainsEquipmentAndItsOriginalNativeToggle() {
        var versions = Map.of("parachutist", "1.1.0", "curios", "9.6.1+1.21.1");
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) if (feature != Feature.PARACHUTIST_RESPONSIVE_DEPLOYMENT) values.put(feature, false);
        values.put(Feature.PARACHUTIST_EQUIPMENT, true);
        for (boolean client : new boolean[]{false, true}) {
            var on = FeatureSelection.select(new FeatureSettings(values), versions, client);
            assertTrue(on.enabled(Feature.PARACHUTIST_RESPONSIVE_DEPLOYMENT));
            assertTrue(on.mixins(client).contains("parachutist.ResponsiveDeploymentMixin"));
            var off = new EnumMap<>(values); off.put(Feature.PARACHUTIST_RESPONSIVE_DEPLOYMENT, false);
            var disabled = FeatureSelection.select(new FeatureSettings(off), versions, client);
            assertTrue(disabled.enabled(Feature.PARACHUTIST_EQUIPMENT));
            assertFalse(disabled.mixins(client).contains("parachutist.ResponsiveDeploymentMixin"));
            assertTrue(disabled.mixins(client).contains("parachutist.ParachuteStateMixin"));
            assertTrue(FeatureSelection.select(new FeatureSettings(values), Map.of(), client).active().isEmpty());
        }
    }
}
