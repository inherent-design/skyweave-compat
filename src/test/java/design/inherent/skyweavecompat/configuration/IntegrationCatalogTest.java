package design.inherent.skyweavecompat.configuration;

import com.google.gson.JsonParser;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.FeatureSelection;
import design.inherent.skyweavecompat.FeatureSettings;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class IntegrationCatalogTest {
    private final IntegrationCatalog catalog = IntegrationCatalog.load();

    @Test void everyCompiledSwitchHasOneExistingIdentityAndParticipatingPrimary() {
        assertEquals(Feature.values().length, catalog.entries().size());
        assertEquals(EnumSet.allOf(Feature.class), catalog.entries().stream().map(IntegrationCatalog.Entry::feature)
                .collect(java.util.stream.Collectors.toSet()));
        var keys = new HashSet<String>();
        for (var entry : catalog.entries()) {
            assertTrue(keys.add(entry.feature().key));
            assertSame(entry, catalog.entry(entry.feature().key));
            assertTrue(entry.mods().contains(entry.primary()));
            assertTrue(entry.mods().contains("minecraft"));
            assertEquals(FeatureSettings.FILE, SettingsCatalog.entry(entry.feature()).filename());
            assertThrows(UnsupportedOperationException.class, () -> entry.mods().add("foreign"));
        }
        assertThrows(IllegalArgumentException.class, () -> catalog.entry("foreign.feature"));
    }

    @Test void everyInspectedFieldUsesTheOriginalStartupSchemaAndOpaqueStoredKey() {
        var store = ReformDocuments.startup(java.nio.file.Path.of("unused-catalog-fixture"),
                new FeatureSettings(Map.of()), Map.of(), true);
        assertEquals("skyweave_compat:features", store.schema().id().toString());
        for (var entry : catalog.entries()) {
            var field = store.schema().field(entry.feature().key, Boolean.class);
            assertEquals(design.inherent.reform.definition.FieldPath.ROOT.field(entry.feature().key), field.path());
        }
        assertFalse(java.nio.file.Files.exists(java.nio.file.Path.of("unused-catalog-fixture")),
                "Catalog schema inspection must not create configuration files");
    }

    @Test void collectionUsesRealTargetsWithoutTurningThemIntoAvailabilityGates() {
        assertEquals("iris", catalog.entry(Feature.TEXT_DISPLAY_LIGHTING.key).primary());
        assertEquals("sodium", catalog.entry(Feature.ACCESSORIES_SODIUM_PREVIEW.key).primary());
        assertEquals("sky_archipelago", catalog.entry(Feature.SNOW_UNDER_TREES_CLIMATE.key).primary());
        var glass = catalog.entry(Feature.MACAW_GLASS.key);
        assertEquals("copycats", glass.primary());
        assertTrue(glass.conditionalPrimary());
        assertFalse(FeatureSelection.dependencies(glass.feature()).containsKey("copycats"));
        assertTrue(catalog.mods(IntegrationCatalog.Host.CLIENT, catalog.entries()).contains("copycats"));
        assertEquals(Feature.values().length, catalog.search("", feature -> feature.key, catalog::modName).size());
        assertTrue(catalog.search(Feature.AMENDMENTS_CAULDRON_MODELS.key, feature -> feature.key, catalog::modName).stream()
                .anyMatch(entry -> !entry.feature().defaultEnabled), "Off-by-default entries remain browsable");
    }

    @Test void globalSearchFindsSecondaryProvidersAcrossHostsAndRequiresAllQueryTerms() {
        var found = catalog.search("moonlight cauldron", feature -> feature.key, catalog::modName);
        assertFalse(found.isEmpty());
        assertTrue(found.stream().allMatch(e -> e.mods().contains("moonlight")));
        assertTrue(found.stream().anyMatch(e -> e.feature() == Feature.TOUCH_CAULDRONS));
        assertTrue(catalog.search("nothing-matches-this", feature -> feature.key, catalog::modName).isEmpty());
    }

    @Test void priorityDoesNotDependOnTranslatedAlphabeticalModNames() {
        var mods = catalog.mods(IntegrationCatalog.Host.CLIENT, catalog.entries());
        assertTrue(mods.indexOf("sky_archipelago") < mods.indexOf("create"));
        assertTrue(mods.indexOf("create") < mods.indexOf("copycats"));
        assertTrue(mods.indexOf("copycats") < mods.indexOf("iris"));
        assertTrue(mods.indexOf("iris") < mods.indexOf("sodium"));
    }

    @Test void corruptMetadataCannotDropDuplicateOrAssignAnUnrelatedSwitch() throws Exception {
        String source;
        try (var in = getClass().getResourceAsStream("/design/inherent/skyweavecompat/integrations.json")) {
            source = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        var root = JsonParser.parseString(source).getAsJsonObject();
        var first = root.getAsJsonArray("integrations").get(0).getAsJsonObject();
        first.addProperty("primary", "foreign");
        assertThrows(IllegalArgumentException.class, () -> new IntegrationCatalog(root.toString()));
        var duplicate = JsonParser.parseString(source).getAsJsonObject();
        duplicate.getAsJsonArray("integrations").add(duplicate.getAsJsonArray("integrations").get(0).deepCopy());
        assertThrows(IllegalArgumentException.class, () -> new IntegrationCatalog(duplicate.toString()));
        var missing = JsonParser.parseString(source).getAsJsonObject();
        missing.getAsJsonArray("integrations").remove(0);
        assertThrows(IllegalArgumentException.class, () -> new IntegrationCatalog(missing.toString()));

    }
}
