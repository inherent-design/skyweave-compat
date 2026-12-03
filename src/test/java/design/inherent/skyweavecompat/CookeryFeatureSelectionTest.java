package design.inherent.skyweavecompat;

import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CookeryFeatureSelectionTest {
    @Test void sickleDisableDefaultsOnAndHasNoRetiredAlias() throws Exception {
        var settings = FeatureSettings.read(new java.io.StringReader(""));
        assertTrue(settings.enabled(Feature.COOKERY_DISABLE_SICKLE));
        assertTrue(FeatureSettings.defaults().contains("kaleidoscope_cookery.disable_sickle=true"));
        assertTrue(FeatureSettings.read(new java.io.StringReader("kaleidoscope_cookery.disable_sickle=false"))
                .values().containsKey(Feature.COOKERY_DISABLE_SICKLE));
        assertFalse(FeatureSettings.read(new java.io.StringReader("kaleidoscope_cookery.disable_sickle=false"))
                .enabled(Feature.COOKERY_DISABLE_SICKLE));
        assertThrows(IllegalArgumentException.class, () -> FeatureSettings.read(
                new java.io.StringReader("kaleidoscope_cookery.perennial_harvest=true")));
    }
    @Test void optionalFurnitureTagsAreIndependentOnBothSides() {
        for (boolean client : new boolean[]{false, true}) {
            var values = new EnumMap<Feature, Boolean>(Feature.class);
            for (var feature : Feature.values()) values.put(feature, false);
            values.put(Feature.COOKERY_OPTIONAL_FURNITURE_TAGS, true);
            assertTrue(FeatureSelection.select(new FeatureSettings(values), Map.of(), client).mixins(client).isEmpty());
            var selected = FeatureSelection.select(new FeatureSettings(values), Map.of("kaleidoscope_cookery", "1.7.0-neoforge+mc1.21.1"), client);
            assertTrue(selected.enabled(Feature.COOKERY_OPTIONAL_FURNITURE_TAGS));
            assertFalse(selected.enabled(Feature.COOKERY_DISABLE_SICKLE));
            assertFalse(selected.enabled(Feature.COOKERY_MILLSTONE));
            assertEquals(java.util.List.of("inventory.CookeryOptionalFurnitureTagsMixin"), selected.mixins(client));
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(new FeatureSettings(values), Map.of("kaleidoscope_cookery", "future"), client));
            values.put(Feature.COOKERY_OPTIONAL_FURNITURE_TAGS, false);
            assertTrue(FeatureSelection.select(new FeatureSettings(values), Map.of("kaleidoscope_cookery", "future"), client).mixins(client).isEmpty());
        }
    }
    @Test void sickleIsIndependentAndOptionalOnBothSides() {
        for (boolean client : new boolean[]{false, true}) {
            var values = new EnumMap<Feature, Boolean>(Feature.class);
            for (var feature : Feature.values()) values.put(feature, false);
            values.put(Feature.COOKERY_DISABLE_SICKLE, true);
            assertTrue(FeatureSelection.select(new FeatureSettings(values), Map.of(), client).mixins(client).isEmpty());
            var selected = FeatureSelection.select(new FeatureSettings(values), Map.of("kaleidoscope_cookery", "1.7.0-neoforge+mc1.21.1"), client);
            assertTrue(selected.enabled(Feature.COOKERY_DISABLE_SICKLE));
            assertFalse(selected.enabled(Feature.COOKERY_MILLSTONE));
            assertEquals(java.util.List.of("inventory.CookeryDisableSickleMixin"), selected.mixins(client));
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(new FeatureSettings(values), Map.of("kaleidoscope_cookery", "future"), client));
            values.put(Feature.COOKERY_DISABLE_SICKLE, false);
            assertTrue(FeatureSelection.select(new FeatureSettings(values), Map.of("kaleidoscope_cookery", "future"), client).mixins(client).isEmpty());
        }
    }
    @Test void migratedAdaptersRefuseTheRetiredProviderButOptOutKeepsItUnconstrained() {
        for (var feature : java.util.List.of(Feature.COOKERY_DISABLE_SICKLE, Feature.COOKERY_MILLSTONE)) {
            for (boolean client : new boolean[]{false, true}) {
                var values = new EnumMap<Feature, Boolean>(Feature.class);
                for (var other : Feature.values()) values.put(other, false);
                values.put(feature, true);
                var failure = assertThrows(IllegalStateException.class, () -> FeatureSelection.select(
                        new FeatureSettings(values), Map.of("kaleidoscope_cookery", "1.6.0-neoforge+mc1.21.1"), client));
                assertTrue(failure.getMessage().contains(feature.key));
                values.put(feature, false);
                assertTrue(FeatureSelection.select(new FeatureSettings(values),
                        Map.of("kaleidoscope_cookery", "1.6.0-neoforge+mc1.21.1"), client).mixins(client).isEmpty());
            }
        }
    }
}
