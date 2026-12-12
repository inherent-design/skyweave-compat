package design.inherent.skyweavecompat;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TransferRetirementAdmissionTest {
    private static FeatureSettings only(boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(Feature.SABLE_TRANSFER_RETIREMENT, enabled);
        return new FeatureSettings(values);
    }
    @Test void exactOptionalCommonHooksSelectOnBothSidesAndOffDoesNotConstrainProviders() {
        var feature = Feature.SABLE_TRANSFER_RETIREMENT;
        var exact = FeatureSelection.dependencies(feature);
        assertTrue(feature.defaultEnabled); assertFalse(FeatureSelection.clientOnly(feature));
        for (boolean client : new boolean[]{false, true}) {
            assertEquals(List.of("sable.SableBlockTransferScopeMixin", "sable.SableMassRetirementMixin"),
                    FeatureSelection.select(only(true), exact, client).mixins(client));
            for (var id : exact.keySet()) {
                var missing = new HashMap<>(exact); missing.remove(id);
                assertTrue(FeatureSelection.select(only(true), missing, client).mixins(client).isEmpty());
                var wrong = new HashMap<>(exact); wrong.put(id, "unqualified");
                assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(true), wrong, client));
                assertTrue(FeatureSelection.select(only(false), wrong, client).mixins(client).isEmpty());
            }
        }
    }
}
