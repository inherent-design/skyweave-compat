package design.inherent.skyweavecompat;

import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SqliteFeatureSelectionTest {
    private static FeatureSettings selected(boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(Feature.DH_SQLITE_PATHS, enabled);
        return new FeatureSettings(values);
    }
    @Test void exactOptionalNativeBoundaryIsIndependentOnBothSides() {
        assertFalse(Feature.DH_SQLITE_PATHS.defaultEnabled); // Pending actual Windows qualification.
        for (boolean client : new boolean[]{false, true}) {
            assertTrue(FeatureSelection.select(selected(true), Map.of("distanthorizons", "3.4.0"), client)
                    .mixins(client).contains("dh.SqlitePathMixin"));
            assertFalse(FeatureSelection.select(selected(true), Map.of(), client).enabled(Feature.DH_SQLITE_PATHS));
            assertFalse(FeatureSelection.select(selected(false), Map.of("distanthorizons", "future"), client)
                    .mixins(client).contains("dh.SqlitePathMixin"));
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(selected(true), Map.of("distanthorizons", "future"), client));
        }
    }
}
