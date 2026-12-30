package design.inherent.skyweavecompat.prison;

import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.FeatureSelection;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PrisonContentAdmissionTest {
    private FeatureSelection selection(Set<Feature> features,Map<String,String> mods) {
        return new FeatureSelection(features,Map.of(),Map.of(),mods);
    }
    @Test void newHooksAreUnavailableForAbsentOldAndDisabledPrison() {
        for(var version:java.util.List.of("","0.2.0","0.2.1","0.2.3","0.2.2-prison-dev.5","0.2.2-prison-dev.6","0.2.2-prison-dev.7","0.2.2-prison-dev.8","0.2.2-prison-dev.13","0.2.2-prison-dev.24","0.2.2-prison-dev.25","0.2.2-prison-dev.26","0.2.2-prison-dev.28")) {
            var mods=Map.of("skyweave_prison",version,"skyweave_resource_patches","0.1.0","chalk","2.0.6");
            assertFalse(PrisonReadiness.content(selection(Set.of(),mods)));
            assertFalse(PrisonReadiness.marks(selection(Set.of(Feature.CHALK_SYMBOL_COMMIT),mods)));
        }
        var mods=Map.of("skyweave_prison","0.2.2-prison-dev.27","skyweave_resource_patches","0.1.0","chalk","2.0.6");
        assertTrue(PrisonReadiness.content(selection(Set.of(),mods)));
        assertFalse(PrisonReadiness.marks(selection(Set.of(),mods)));
        assertTrue(PrisonReadiness.marks(selection(Set.of(Feature.CHALK_SYMBOL_COMMIT),mods)));
        assertFalse(PrisonReadiness.content(selection(Set.of(),Map.of("skyweave_prison","0.2.2-prison-dev.27"))));
    }
}
