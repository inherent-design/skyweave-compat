package design.inherent.skyweavecompat;

import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class InitializationFeatureSelectionTest {
    private static FeatureSettings only(boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(Feature.DH_INITIALIZATION, enabled); return new FeatureSettings(values);
    }
    @Test void optionalExactProviderAndPhysicalSideRemainIndependent() {
        assertFalse(Feature.DH_INITIALIZATION.defaultEnabled);
        for (boolean client : new boolean[]{false, true}) {
            var mixins = FeatureSelection.select(only(true), Map.of("distanthorizons", "3.4.0"), client).mixins(client);
            assertTrue(mixins.contains("dh.RepoInitializationMixin"));
            assertEquals(client, mixins.contains("dh.ClientLevelFactoryMixin"));
            assertEquals(client, mixins.contains("dh.ClientLevelBindingMixin"));
            assertEquals(client, mixins.contains("dh.ClientLevelInitializationMixin"));
            assertFalse(FeatureSelection.select(only(true), Map.of(), client).enabled(Feature.DH_INITIALIZATION));
            assertFalse(FeatureSelection.select(only(false), Map.of("distanthorizons", "future"), client).enabled(Feature.DH_INITIALIZATION));
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(true), Map.of("distanthorizons", "future"), client));
        }
    }
}
