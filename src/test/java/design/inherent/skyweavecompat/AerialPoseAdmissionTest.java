package design.inherent.skyweavecompat;

import static design.inherent.skyweavecompat.AdmissionAssertions.assertUnavailable;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AerialPoseAdmissionTest {
    private static final List<String> HOOKS=List.of("client.AerialLocomotionSignalMixin","client.AerialBodyPoseMixin");
    private static FeatureSettings only(Feature... selected) {
        var values=new EnumMap<Feature,Boolean>(Feature.class);
        for(var feature:Feature.values())values.put(feature,false);
        for(var feature:selected)values.put(feature,true);
        return new FeatureSettings(values);
    }
    private static FeatureSettings enabled(Feature feature) {
        return feature==Feature.MOVES_UMBRELLA_GLIDE_POSE?only(feature,Feature.MOVES_UMBRELLA_POSE):only(feature);
    }
    @Test void eachProviderHasIndependentClientAdmissionAndExplicitOff() {
        for(var feature:List.of(Feature.MOVES_CANOPY_POSE,Feature.MOVES_GRAPPLE_POSE,Feature.MOVES_UMBRELLA_GLIDE_POSE)) {
            var providers=FeatureSelection.dependencies(feature);
            assertTrue(feature.defaultEnabled);assertTrue(FeatureSelection.clientOnly(feature));
            var hooks=FeatureSelection.select(enabled(feature),providers,true).mixins(true);
            assertTrue(hooks.containsAll(HOOKS));assertEquals(hooks.size(),new HashSet<>(hooks).size());
            assertTrue(FeatureSelection.select(enabled(feature),providers,false).mixins(false).isEmpty());
            assertTrue(FeatureSelection.select(only(),providers,true).mixins(true).isEmpty());
            for(var id:providers.keySet()) {
                var missing=new HashMap<>(providers);missing.remove(id);
                assertTrue(FeatureSelection.select(enabled(feature),missing,true).mixins(true).isEmpty());
                var wrong=new HashMap<>(providers);wrong.put(id,providers.get(id)+"-changed");
                assertUnavailable(()->FeatureSelection.select(enabled(feature),wrong,true));
                assertTrue(FeatureSelection.select(only(),wrong,true).mixins(true).isEmpty());
                assertTrue(FeatureSelection.select(enabled(feature),wrong,false).mixins(false).isEmpty());
            }
        }
    }
    @Test void umbrellaArmOptOutAlsoDisablesItsGlideBodyAndOtherProvidersStayIndependent() {
        assertFalse(FeatureSelection.select(only(Feature.MOVES_UMBRELLA_GLIDE_POSE),
                FeatureSelection.dependencies(Feature.MOVES_UMBRELLA_GLIDE_POSE),true).enabled(Feature.MOVES_UMBRELLA_GLIDE_POSE));
        var providers=new HashMap<>(FeatureSelection.dependencies(Feature.MOVES_CANOPY_POSE));
        providers.put("artifacts","unqualified");providers.put("grapplemod","unqualified");
        assertEquals(HOOKS,FeatureSelection.select(only(Feature.MOVES_CANOPY_POSE),providers,true).mixins(true));
    }
}
