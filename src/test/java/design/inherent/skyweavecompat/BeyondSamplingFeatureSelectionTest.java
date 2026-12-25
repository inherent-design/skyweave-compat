package design.inherent.skyweavecompat;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BeyondSamplingFeatureSelectionTest {
    @Test void boundsAndDensityHaveSeparateOptOutsAndOneMixin() {
        for (boolean bounds : new boolean[]{false, true}) for (boolean sampling : new boolean[]{false, true}) {
            var values = new EnumMap<Feature, Boolean>(Feature.class);
            for (var feature : Feature.values()) values.put(feature, false);
            values.put(Feature.BEYOND_FLUID_BOUNDS, bounds); values.put(Feature.BEYOND_FLUID_SAMPLING, sampling);
            var selection = FeatureSelection.select(new FeatureSettings(values), Map.of("sable", "2.0.6", "sable_beyond", "0.5.0"), false);
            assertEquals(bounds, selection.enabled(Feature.BEYOND_FLUID_BOUNDS));
            assertEquals(sampling, selection.enabled(Feature.BEYOND_FLUID_SAMPLING));
            assertEquals(bounds || sampling ? 1 : 0, selection.mixins(false).stream().filter("beyond.FluidSamplingMixin"::equals).count());
            assertFalse(FeatureSelection.select(new FeatureSettings(values), Map.of(), false).enabled(Feature.BEYOND_FLUID_BOUNDS));
        }
        assertFalse(Feature.BEYOND_FLUID_BOUNDS.defaultEnabled);
    }
    @Test void thinSamplingHasIndependentOptionalExactAdmissionOnEitherSide() {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(Feature.BEYOND_FLUID_SAMPLING, true);
        var on = new FeatureSettings(values);
        var mods = Map.of("sable", "2.0.6", "sable_beyond", "0.5.0");
        assertFalse(Feature.BEYOND_FLUID_SAMPLING.defaultEnabled);
        for (boolean client : new boolean[]{false, true}) {
            var selected = FeatureSelection.select(on, mods, client);
            assertTrue(selected.mixins(client).contains("beyond.FluidSamplingMixin"));
            for (var missing : mods.keySet()) {
                var partial = new HashMap<>(mods); partial.remove(missing);
                assertFalse(FeatureSelection.select(on, partial, client).enabled(Feature.BEYOND_FLUID_SAMPLING));
            }
            var future = new HashMap<>(mods); future.put("sable_beyond", "future");
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(on, future, client));
            values.put(Feature.BEYOND_FLUID_SAMPLING, false);
            assertDoesNotThrow(() -> FeatureSelection.select(new FeatureSettings(values), future, client));
            values.put(Feature.BEYOND_FLUID_SAMPLING, true);
        }
    }
}
