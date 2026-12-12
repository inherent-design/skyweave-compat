package design.inherent.skyweavecompat;

import static design.inherent.skyweavecompat.AdmissionAssertions.assertUnavailable;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NativeUseArmAdmissionTest {
    private static FeatureSettings only(Feature... selected) {
        var values = new EnumMap<Feature,Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature,false);
        for (var feature : selected) values.put(feature,true);
        return new FeatureSettings(values);
    }

    @Test void independentClientFeaturesShareOneHookWithoutConstrainingAbsentOrDisabledProviders() {
        for (var feature : List.of(Feature.MOVES_NATIVE_USE_ARMS,Feature.MOVES_UMBRELLA_POSE)) {
            var exact=FeatureSelection.dependencies(feature);
            assertTrue(feature.defaultEnabled); assertTrue(FeatureSelection.clientOnly(feature));
            assertNull(FeatureSelection.prerequisite(feature));
            assertEquals(List.of("client.NativeUseArmPoseMixin"),FeatureSelection.select(only(feature),exact,true).mixins(true));
            assertTrue(FeatureSelection.select(only(feature),exact,false).mixins(false).isEmpty());
            for (var id : exact.keySet()) {
                var absent=new HashMap<>(exact); absent.remove(id);
                assertTrue(FeatureSelection.select(only(feature),absent,true).mixins(true).isEmpty());
                for (var wrong : List.of("unknown",exact.get(id)+"-changed")) {
                    var changed=new HashMap<>(exact); changed.put(id,wrong);
                    assertUnavailable(()->FeatureSelection.select(only(feature),changed,true));
                    assertTrue(FeatureSelection.select(only(),changed,true).mixins(true).isEmpty());
                    assertTrue(FeatureSelection.select(only(feature),changed,false).mixins(false).isEmpty());
                }
            }
        }
        var providers=Map.of("minecraft","1.21.1","punchy_moves","1.1","artifacts","13.2.5");
        assertEquals(List.of("client.NativeUseArmPoseMixin"),FeatureSelection.select(
                only(Feature.MOVES_NATIVE_USE_ARMS,Feature.MOVES_UMBRELLA_POSE),providers,true).mixins(true));
        var unrelated=new HashMap<>(providers); unrelated.put("artifacts","unqualified");
        assertEquals(List.of("client.NativeUseArmPoseMixin"),FeatureSelection.select(only(Feature.MOVES_NATIVE_USE_ARMS),unrelated,true).mixins(true));
    }
}
