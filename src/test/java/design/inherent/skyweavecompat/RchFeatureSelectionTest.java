package design.inherent.skyweavecompat;

import static org.junit.jupiter.api.Assertions.*;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RchFeatureSelectionTest {
    @Test void defaultAdmissionIsOptionalExactAndExplicitFalseRemovesEveryHook() {
        var feature = Feature.RCH_EXPANDED_CROPS;
        var providers = Map.of("rightclickharvest", "4.7.2+1.21.1", "jamlib", "1.3.6+1.21.1", "architectury", "13.0.12");
        var settings = new EnumMap<Feature, Boolean>(Feature.class);
        for (var other : Feature.values()) if (other != feature) settings.put(other, false);
        for (boolean client : new boolean[]{false, true}) {
            var active = FeatureSelection.select(new FeatureSettings(settings), providers, client);
            assertTrue(active.enabled(feature));
            assertEquals(2, active.mixins(client).size());
            for (var provider : providers.keySet()) {
                var missing = new HashMap<>(providers); missing.remove(provider);
                assertTrue(FeatureSelection.select(new FeatureSettings(settings), missing, client).mixins(client).isEmpty());
                var future = new HashMap<>(providers); future.put(provider, "999");
                assertThrows(IllegalStateException.class, () -> FeatureSelection.select(new FeatureSettings(settings), future, client));
                var off = new EnumMap<>(settings); off.put(feature, false);
                assertTrue(FeatureSelection.select(new FeatureSettings(off), future, client).mixins(client).isEmpty());
            }
        }
    }
    @Test void eitherRchAdapterCanBeDisabledWithoutDuplicateSharedAccessors() {
        var providers = Map.of("rightclickharvest", "4.7.2+1.21.1", "jamlib", "1.3.6+1.21.1", "architectury", "13.0.12");
        for (boolean expanded : new boolean[]{false, true}) for (boolean footprints : new boolean[]{false, true}) {
            var values = new EnumMap<Feature, Boolean>(Feature.class);
            for (var feature : Feature.values()) values.put(feature, false);
            values.put(Feature.RCH_EXPANDED_CROPS, expanded); values.put(Feature.RCH_HOE_FOOTPRINTS, footprints);
            for (boolean client : new boolean[]{false, true}) {
                var hooks = FeatureSelection.select(new FeatureSettings(values), providers, client).mixins(client);
                assertEquals(hooks.size(), new java.util.HashSet<>(hooks).size());
                assertEquals(expanded && footprints ? 3 : expanded || footprints ? 2 : 0, hooks.size());
            }
        }
    }
}
