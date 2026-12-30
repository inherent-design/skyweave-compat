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
    private static final EnumSet<Feature> ENVIRONMENT = EnumSet.of(Feature.ISLAND_CLOUDS, Feature.ISLAND_VOID,
            Feature.ISLAND_SHADER_ENVIRONMENT, Feature.SABLE_CLIMATE, Feature.PRESSURE,
            Feature.SNOW_REAL_MAGIC_CLIMATE, Feature.SNOW_UNDER_TREES_CLIMATE);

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
        // Search readers and command guidance follow either provider. Regional selection has its own exact hook assertions.
        features.removeAll(List.of(Feature.STRUCTURE_LOCATION, Feature.STRUCTURE_COMMAND, Feature.C2ME_SEARCH));
        features.removeAll(List.of(Feature.DH_CACHE, Feature.DH_SHUTDOWN));
        features.removeAll(ENVIRONMENT);
        features.removeAll(List.of(Feature.BLUEMAP, Feature.DELIVERY_DISTANCE, Feature.DELIVERY_CHUNKS,
                Feature.DELIVERY_LANDING, Feature.DELIVERY_STRUCTURE_SEARCH));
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

    @Test void distantHorizonsKeepsSaveIsolationAndBoundedShutdownAcrossProviders() {
        var options = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) options.put(feature, feature == Feature.DH_CACHE || feature == Feature.DH_SHUTDOWN);
        var settings = new FeatureSettings(options);
        var dh = Map.of("distanthorizons", "3.4.1");
        for (boolean client : List.of(false, true)) {
            assertTrue(FeatureSelection.select(settings, dh, client).active().isEmpty());
            for (var provider : List.of(Map.of("skyweave", "0.1.0-SNAPSHOT"), Map.of("sky_archipelago", "1.4"))) {
                var installed = new HashMap<>(dh);
                installed.putAll(provider);
                var selection = FeatureSelection.select(settings, installed, client);
                assertEquals(EnumSet.of(Feature.DH_CACHE, Feature.DH_SHUTDOWN), selection.active());
                var hooks = selection.mixins(client);
                assertTrue(hooks.containsAll(List.of("dh.ChunkUnloadBudgetMixin", "dh.WorldLevelKeyMixin")));
                assertEquals(client, hooks.contains("dh.LegacyCacheMixin"));
                assertTrue(FeatureSelection.select(settings, provider, client).active().isEmpty());
            }
        }
    }

    @Test void islandEnvironmentKeepsSideAndExternalProviderChecksWithoutLegacyClimate() {
        var options = new EnumMap<Feature, Boolean>(Feature.class);
        for (var f : Feature.values()) options.put(f, ENVIRONMENT.contains(f));
        var mods = new HashMap<String,String>();
        for (var f : ENVIRONMENT) mods.putAll(FeatureSelection.dependencies(f));
        mods.remove("sky_archipelago");
        mods.put("skyweave", "0.1.0-SNAPSHOT");
        for (boolean client : List.of(false, true)) {
            var selected = FeatureSelection.select(new FeatureSettings(options), mods, client);
            var expected = EnumSet.copyOf(ENVIRONMENT);
            if (!client) expected.removeAll(List.of(Feature.ISLAND_CLOUDS, Feature.ISLAND_VOID, Feature.ISLAND_SHADER_ENVIRONMENT));
            assertEquals(expected, selected.active());
            assertEquals(client, selected.mixins(client).contains("client.ShaderClimateMixin"));
            assertTrue(selected.mixins(client).contains("DimensionPhysicsMixin"));
            assertFalse(selected.mixins(client).contains("SableClimateMixin"));
            assertFalse(selected.mixins(client).contains("GenerationClimateMixin"));
            for (var feature : expected) {
                var required = new HashMap<>(FeatureSelection.dependencies(feature));
                required.remove("sky_archipelago");
                required.put("skyweave", "0.1.0-SNAPSHOT");
                assertEquals(required.keySet(), selected.dependencyDescriptions(feature).keySet());
                for (String dependency : required.keySet()) {
                    var without = new HashMap<>(mods);
                    without.remove(dependency);
                    assertFalse(FeatureSelection.select(new FeatureSettings(options), without, client).enabled(feature));
                }
            }
        }
        options.replaceAll((feature, enabled) -> false);
        mods.put("sable", "future");
        assertTrue(FeatureSelection.select(new FeatureSettings(options), mods, true).active().isEmpty());
    }

    @Test void deliveryKeepsEndpointAndSearchOwnershipWithoutWayfinder() {
        var options = new EnumMap<Feature, Boolean>(Feature.class);
        for (var f : Feature.values()) options.put(f, false);
        var services = EnumSet.of(Feature.DELIVERY_CHUNKS, Feature.DELIVERY_STRUCTURE_SEARCH,
                Feature.DELIVERY_DISTANCE, Feature.DELIVERY_LANDING, Feature.BLUEMAP);
        var mods = new HashMap<String,String>();
        for (var feature : services) {
            mods.putAll(FeatureSelection.dependencies(feature));
            options.put(feature, true);
        }
        mods.remove("sky_archipelago");
        mods.put("skyweave", "0.1.0-SNAPSHOT");
        for (boolean client : List.of(false, true)) {
            var selection = FeatureSelection.select(new FeatureSettings(options), mods, client);
            var expected = EnumSet.copyOf(services);
            if (client) expected.remove(Feature.BLUEMAP);
            assertEquals(expected, selection.active());
            assertEquals(Feature.DELIVERY_CHUNKS, selection.activePrerequisite(Feature.DELIVERY_STRUCTURE_SEARCH));
            var mixins = selection.mixins(client);
            assertTrue(mixins.containsAll(List.of("DeliveryDistanceMixin", "DeliveryLandingMixin",
                    "DeliverySearchMixin", "StructureSearchCacheAccess", "StructureSearchChunksAccess")));
            assertFalse(mixins.contains("StructureSearchStorageMixin"));
        }
        options.put(Feature.DELIVERY_CHUNKS, false);
        var disabled = FeatureSelection.select(new FeatureSettings(options), mods, false);
        assertFalse(disabled.enabled(Feature.DELIVERY_STRUCTURE_SEARCH));
        assertFalse(disabled.mixins(false).contains("StructureSearchChunksAccess"));
        mods.remove("skyvillages");
        mods.remove("bluemap");
        assertEquals(EnumSet.of(Feature.DELIVERY_DISTANCE), FeatureSelection.select(new FeatureSettings(options), mods, false).active());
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
