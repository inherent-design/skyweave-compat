package design.inherent.skyweavecompat;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RetiredWorldAdmissionTest {
    private FeatureSettings only(Feature selected, boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(selected, enabled);
        return new FeatureSettings(values);
    }

    @Test void eachCommonLifetimeRepairIsIndependentAndInactiveBeforeUnknownTargets() {
        var targets = Map.of(Feature.GRAPPLE_SABLE_WORLD_LIFECYCLE, "lifecycle.GrappleSableWorldsMixin",
                Feature.COPYCATS_SERVER_LIFECYCLE, "lifecycle.CopycatsServerSupplierMixin");
        for (var entry : targets.entrySet()) {
            var feature = entry.getKey(); var providers = FeatureSelection.dependencies(feature);
            assertTrue(feature.defaultEnabled);
            for (boolean client : List.of(false, true)) {
                assertEquals(List.of(entry.getValue()), FeatureSelection.select(only(feature, true), providers, client).mixins(client));
                assertTrue(FeatureSelection.select(only(feature, false), providers, client).mixins(client).isEmpty());
                for (var provider : providers.keySet()) {
                    var missing = new HashMap<>(providers); missing.remove(provider);
                    assertTrue(FeatureSelection.select(only(feature, true), missing, client).mixins(client).isEmpty());
                    var changed = new HashMap<>(providers); changed.put(provider, "future");
                    AdmissionAssertions.assertUnavailable(() -> FeatureSelection.select(only(feature, true), changed, client));
                    assertTrue(FeatureSelection.select(only(feature, false), changed, client).mixins(client).isEmpty());
                }
            }
        }
    }

    @Test void theStableSablePresenceContractDoesNotBroadenThePrivateNestedModuleTarget() {
        var feature = Feature.GRAPPLE_SABLE_WORLD_LIFECYCLE;
        var providers = new HashMap<>(FeatureSelection.dependencies(feature));
        providers.put("sable", "2.0.7");
        assertTrue(FeatureSelection.select(only(feature, true), providers, false).enabled(feature));
        providers.put("grapplemodcompat_sable", "1.1+1.21.1.neoforge");
        AdmissionAssertions.assertUnavailable(() -> FeatureSelection.select(only(feature, true), providers, false));
    }
}
