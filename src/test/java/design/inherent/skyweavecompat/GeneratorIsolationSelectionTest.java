package design.inherent.skyweavecompat;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Missing Sky Arch must not select its hooks merely because another island generator is installed. */
class GeneratorIsolationSelectionTest {
    private static EnumSet<Feature> archFeatures() {
        var features = EnumSet.noneOf(Feature.class);
        for (var feature : Feature.values()) {
            if (FeatureSelection.dependencies(feature).containsKey("sky_archipelago")) features.add(feature);
            for (var parent = FeatureSelection.prerequisite(feature); parent != null; parent = FeatureSelection.prerequisite(parent))
                if (parent == Feature.TERRAIN) features.add(feature);
        }
        assertTrue(features.containsAll(List.of(Feature.TERRAIN, Feature.ORE_PLACEMENT, Feature.CARVERS,
                Feature.CAVE_BIOMES, Feature.CLIMATE, Feature.STRUCTURE_DISTRIBUTION, Feature.GROUND_SUPPORT)));
        // The regional generator owns placement. Compat can still supply the pack's rules and dimension access.
        features.removeAll(List.of(Feature.NETHER_ACCESS, Feature.ORE_PLACEMENT));
        return features;
    }

    private static FeatureSettings requested(boolean terrain) {
        var choices = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) choices.put(feature, false);
        for (var feature : archFeatures()) choices.put(feature, true);
        choices.put(Feature.TERRAIN, terrain);
        return new FeatureSettings(choices);
    }

    @Test void noSkyArchSelectsNoLegacyGenerationHooksForNativeOrSkyweaveOnEitherSide() {
        var providers = new HashMap<String, String>();
        for (var feature : archFeatures()) providers.putAll(FeatureSelection.dependencies(feature));
        providers.remove("sky_archipelago");
        for (boolean client : List.of(false, true)) {
            var vanilla = FeatureSelection.select(requested(true), providers, client);
            providers.put("skyweave", "0.1.0-SNAPSHOT");
            var skyweave = FeatureSelection.select(requested(true), providers, client);
            providers.remove("skyweave");
            assertTrue(vanilla.active().isEmpty());
            assertEquals(vanilla.active(), skyweave.active());
            assertEquals(vanilla.reasons(), skyweave.reasons());
            assertTrue(vanilla.mixins(client).isEmpty());
            assertTrue(skyweave.mixins(client).isEmpty());
            assertEquals(FeatureSelection.InactiveKind.MISSING, skyweave.reasons().get(Feature.TERRAIN).kind());
        }
    }

    @Test void regionalOreRulesNeverActivateTheSkyArchMixins() {
        for (boolean client : List.of(false, true)) {
            var options = new EnumMap<Feature, Boolean>(Feature.class);
            for (var feature : Feature.values()) options.put(feature, false);
            for (var mods : List.of(Map.of("skyweave", "0.1.0-SNAPSHOT"),
                    Map.of("skyweave", "0.1.0-SNAPSHOT", "sky_archipelago", "1.4"))) {
                options.put(Feature.ORE_PLACEMENT, true);
                var selected = FeatureSelection.select(new FeatureSettings(options), mods, client);
                assertEquals(EnumSet.of(Feature.ORE_PLACEMENT), selected.active());
                assertTrue(selected.mixins(client).isEmpty());
                assertNull(selected.activePrerequisite(Feature.ORE_PLACEMENT));
                assertEquals(java.util.Set.of("skyweave"), selected.dependencyDescriptions(Feature.ORE_PLACEMENT).keySet());
                options.put(Feature.ORE_PLACEMENT, false);
                assertTrue(FeatureSelection.select(new FeatureSettings(options), mods, client).active().isEmpty());
                assertTrue(FeatureSelection.select(new FeatureSettings(options), Map.of("skyweave","future"), client).active().isEmpty());
            }
            options.put(Feature.ORE_PLACEMENT, true);
            assertFalse(FeatureSelection.select(new FeatureSettings(options), Map.of("sky_archipelago", "1.4"), client)
                    .enabled(Feature.ORE_PLACEMENT));
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(new FeatureSettings(options),
                    Map.of("skyweave","future"), client));
        }
    }

    @Test void regionalAccessDoesNotStartAnotherGenerator() {
        var both = Map.of("skyweave", "0.1.0-SNAPSHOT", "sky_archipelago", "1.4");
        for (boolean client : List.of(false, true)) {
            for (var mods : List.of(Map.of("skyweave", "0.1.0-SNAPSHOT"), both)) {
                var options = new EnumMap<Feature, Boolean>(Feature.class);
                for (var feature : Feature.values()) options.put(feature, false);
                options.put(Feature.NETHER_ACCESS, true);
                options.put(Feature.TERRAIN, true);
                var selected = FeatureSelection.select(new FeatureSettings(options), mods, client);
                assertEquals(EnumSet.of(Feature.NETHER_ACCESS), selected.active());
                assertTrue(selected.mixins(client).contains("ClosedDimensionLoginMixin"));
                assertNull(selected.activePrerequisite(Feature.NETHER_ACCESS));
                assertEquals(java.util.Set.of("skyweave"), selected.dependencyDescriptions(Feature.NETHER_ACCESS).keySet());
                options.put(Feature.NETHER_ACCESS, false);
                assertTrue(FeatureSelection.select(new FeatureSettings(options), mods, client).mixins(client).isEmpty());
                options.put(Feature.NETHER_ACCESS, true);
                assertThrows(IllegalStateException.class, () -> FeatureSelection.select(
                        new FeatureSettings(options), Map.of("skyweave", "future"), client));
            }
        }
    }

    @Test void terrainOptOutClosesItsWholePrerequisiteTreeEvenWhenSkyArchIsInstalled() {
        var providers = new HashMap<String, String>();
        for (var feature : archFeatures()) providers.putAll(FeatureSelection.dependencies(feature));
        for (boolean client : List.of(false, true)) {
            var selected = FeatureSelection.select(requested(false), providers, client);
            for (var feature : archFeatures()) {
                boolean terrainChild = feature == Feature.TERRAIN;
                for (var parent = FeatureSelection.prerequisite(feature); parent != null; parent = FeatureSelection.prerequisite(parent))
                    terrainChild |= parent == Feature.TERRAIN;
                if (terrainChild) assertFalse(selected.enabled(feature), feature.key);
            }
            assertEquals(FeatureSelection.InactiveKind.DISABLED, selected.reasons().get(Feature.TERRAIN).kind());
        }
    }

    @Test void skyArchTerrainCanStillSelectOnlyWithItsActualProvider() {
        var choices = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) choices.put(feature, false);
        choices.put(Feature.TERRAIN, true);
        for (boolean client : List.of(false, true)) {
            assertTrue(FeatureSelection.select(new FeatureSettings(choices),
                    FeatureSelection.dependencies(Feature.TERRAIN), client).enabled(Feature.TERRAIN));
            assertFalse(FeatureSelection.select(new FeatureSettings(choices),
                    Map.of("skyweave", "0.1.0-SNAPSHOT"), client).enabled(Feature.TERRAIN));
        }
    }
}
