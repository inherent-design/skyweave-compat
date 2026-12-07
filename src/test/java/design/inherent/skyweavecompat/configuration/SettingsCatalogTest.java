package design.inherent.skyweavecompat.configuration;

import com.google.gson.JsonParser;
import design.inherent.skyweavecompat.Feature;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.HashSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SettingsCatalogTest {
    @Test void nativeKeybindingRowHasItsOwnDocumentCaption() throws Exception {
        try (var reader = new InputStreamReader(getClass().getResourceAsStream(
                "/assets/skyweave_compat/lang/en_us.json"), StandardCharsets.UTF_8)) {
            var text = JsonParser.parseReader(reader).getAsJsonObject();
            var key = "key.skyweave_compat.wayfinder";
            var caption = "skyweave_compat:settings/controls/fields/" + key;
            assertTrue(text.has(caption), "The Controls document uses its field translation, not the native mapping key");
            assertEquals(text.get(key).getAsString(), text.get(caption).getAsString());
            assertTrue(text.has(caption + ".help"));
        }
    }

    @Test void startupCatalogKeepsAllNativeFieldLabelsWithoutPerSwitchSections() throws Exception {
        var catalog=SettingsCatalog.startupCatalog();
        assertEquals(1,catalog.sections().size());
        assertEquals(design.inherent.reform.definition.FieldPath.ROOT,catalog.sections().getFirst().path());
        try(var reader=new InputStreamReader(getClass().getResourceAsStream("/assets/skyweave_compat/lang/en_us.json"),StandardCharsets.UTF_8)) {
            var text=JsonParser.parseReader(reader).getAsJsonObject();
            for(var feature:Feature.values()) {
                var entry=SettingsCatalog.entry(feature);String prefix="skyweave_compat:settings/features/fields/"+feature.key;
                assertTrue(text.has(entry.labelKey()) && text.has(prefix), feature.key+" caption keys");
                assertTrue(text.has(entry.summaryKey()) && text.has(prefix+".help"), feature.key+" help keys");
                assertEquals(text.get(entry.labelKey()),text.get(prefix),feature.key+" native caption");
                assertEquals(text.get(entry.summaryKey()),text.get(prefix+".help"),feature.key+" native help");
            }
        }
    }

    @Test void authoredRangesUsePresentationIdsAndRetainExactSourcePaths() {
        for (var file : SettingsCatalog.FILES) {
            var ids = new HashSet<String>();
            for (var pair : SettingsCatalog.ranges(file.filename())) {
                assertTrue(ids.add(pair.id()), file.filename());
                var range = assertDoesNotThrow(() -> new design.inherent.reform.presentation.FormPresentation.Range(
                        pair.id(), pair.labelKey(), "Zoom range", "",
                        ReformDocuments.path(pair.minimum()), ReformDocuments.path(pair.maximum())));
                assertEquals(ReformDocuments.path(pair.minimum()), range.minimum());
                assertEquals(ReformDocuments.path(pair.maximum()), range.maximum());
            }
        }
        var zoom = SettingsCatalog.ranges("skyweave_compat-hoofprint.json").getFirst();
        assertEquals("zoomMinimum", zoom.minimum());
        assertEquals("zoomMaximum", zoom.maximum());
    }

    @Test void everySwitchHasOneHomeAndEveryOwnedFileIsReachable() {
        assertEquals(SettingsCatalog.Task.HARVESTING, SettingsCatalog.task(SettingsCatalog.Group.FISHING),
                "Fishing belongs with harvesting and food, retaining its independent feature fields");
        var found=EnumSet.noneOf(Feature.class);
        for(var group:SettingsCatalog.Group.values())for(var feature:SettingsCatalog.features(group))assertTrue(found.add(feature));
        assertEquals(EnumSet.allOf(Feature.class),found);
        var files=new HashSet<String>();
        for(var entry:SettingsCatalog.FILES){assertTrue(files.add(entry.filename()));assertFalse(entry.filename().contains("/"));if(entry.group()!=null)assertNotNull(entry.group().category);}
    }
    @Test void catalogueTranslationsExistWithoutLoadingOptionalMods() throws Exception {
        try(var reader=new InputStreamReader(getClass().getResourceAsStream("/assets/skyweave_compat/lang/en_us.json"),StandardCharsets.UTF_8)){
            var text=JsonParser.parseReader(reader).getAsJsonObject();
            for(var group:SettingsCatalog.Group.values())assertTrue(text.has("skyweave_compat.settings.mod."+group.label),group.name());
            for(var file:SettingsCatalog.FILES){assertTrue(text.has(file.labelKey()),file.filename());assertTrue(text.has(file.summaryKey()),file.filename());}
            for(var feature:Feature.values())assertTrue(text.has("skyweave_compat.settings.summary."+feature.key),feature.key);
            for (var feature : Feature.values()) {
                var entry = SettingsCatalog.entry(feature);
                String field = "skyweave_compat:settings/features/fields/" + feature.key;
                assertTrue(text.has(field), feature.key);
                assertEquals(text.get(entry.labelKey()), text.get(field), feature.key);
                assertEquals(text.get(entry.summaryKey()), text.get(field + ".help"), feature.key);
            }
            var shapes = JsonSettings.find("skyweave_compat-shapes.json");
            translatedFields(text, JsonParser.parseString(shapes.defaults()).getAsJsonObject(), "skyweave_compat.settings.field.shapes");
        }
    }
    @Test void metadataHasCompleteTimingCaptionsAndKeepsLocalClientFilesDistinctFromWorldPolicy() throws Exception {
        try (var reader = new InputStreamReader(getClass().getResourceAsStream("/assets/skyweave_compat/lang/en_us.json"), StandardCharsets.UTF_8)) {
            var text = JsonParser.parseReader(reader).getAsJsonObject();
            for (var timing : SettingsCatalog.Timing.values()) assertTrue(text.has(
                    "skyweave_compat.settings.metadata.requirement." + timing.name().toLowerCase(java.util.Locale.ROOT)), timing.name());
            for (var scope : SettingsCatalog.Scope.values()) assertTrue(text.has(
                    "skyweave_compat.settings.metadata.scope." + scope.name().toLowerCase(java.util.Locale.ROOT)), scope.name());
        }
        for (var file : SettingsCatalog.FILES) {
            if (java.util.Set.of("rendering_client", "journal", "wayfinder_client", "hoofprint_zoom", "link_gui_client").contains(file.help()))
                assertEquals(SettingsCatalog.Scope.CLIENT, file.scope(), file.filename());
            if (java.util.Set.of("wayfinder", "structure_search", "generation").contains(file.help()))
                assertEquals(SettingsCatalog.Scope.SERVER, file.scope(), file.filename());
        }
    }

    private static void translatedFields(com.google.gson.JsonObject text, com.google.gson.JsonObject fields, String prefix) {
        for (var entry : fields.entrySet()) {
            String key = prefix + "." + entry.getKey();
            assertTrue(text.has(key), key);
            if (entry.getValue().isJsonObject()) translatedFields(text, entry.getValue().getAsJsonObject(), key);
            else assertTrue(text.has(key + ".help"), key + ".help");
        }
    }
    @Test void experimentalAnimationSettingsShareNavigationWithoutSharingSelection() {
        for (var group : java.util.List.of(SettingsCatalog.Group.PLAYER_ANIMATION, SettingsCatalog.Group.PUNCHY, SettingsCatalog.Group.MODEFITE))
            assertEquals(SettingsCatalog.Task.ANIMATION, SettingsCatalog.task(group), group.name());
        var units = java.util.List.of(Feature.AMENDMENTS_CAULDRON_MODELS, Feature.FWA_CAULDRONS,
                Feature.FWA_JUKEBOXES, Feature.SUBTLE_CAULDRON_PARTICLES, Feature.TOUCH_CAULDRONS);
        var keys = new HashSet<String>();
        for (var feature : units) {
            assertEquals(SettingsCatalog.Task.BLOCK_EFFECTS, SettingsCatalog.task(SettingsCatalog.group(feature)), feature.key);
            assertTrue(keys.add(feature.key), feature.key);
            var entry = SettingsCatalog.entry(feature);
            assertEquals(design.inherent.skyweavecompat.FeatureSettings.FILE, entry.filename());
            assertEquals(SettingsCatalog.Timing.GAME_RESTART, entry.timing());
            assertEquals(SettingsCatalog.Scope.CLIENT, SettingsCatalog.scope(feature));
            assertFalse(new design.inherent.skyweavecompat.FeatureSettings(java.util.Map.of()).enabled(feature), feature.key);
        }
        assertNull(design.inherent.skyweavecompat.FeatureSelection.prerequisite(Feature.AMENDMENTS_CAULDRON_MODELS));
        assertNull(design.inherent.skyweavecompat.FeatureSelection.prerequisite(Feature.FWA_JUKEBOXES));
        assertNull(design.inherent.skyweavecompat.FeatureSelection.prerequisite(Feature.TOUCH_CAULDRONS));
        assertEquals(Feature.FWA_CAULDRONS,
                design.inherent.skyweavecompat.FeatureSelection.prerequisite(Feature.SUBTLE_CAULDRON_PARTICLES));
    }


    @org.junit.jupiter.api.Test void taskNavigationGroupsGameplayAcrossProvidersWithoutChangingOwners() {
        assertEquals(SettingsCatalog.Task.HARVESTING, SettingsCatalog.task(SettingsCatalog.Group.HARVEST));
        assertEquals(SettingsCatalog.Task.HARVESTING, SettingsCatalog.task(SettingsCatalog.Group.COOKERY));
        assertEquals(SettingsCatalog.Task.EQUIPMENT, SettingsCatalog.task(SettingsCatalog.Group.COMBAT));
        assertEquals(SettingsCatalog.Task.EQUIPMENT, SettingsCatalog.task(SettingsCatalog.Group.EASY_ANVILS));
        assertEquals(SettingsCatalog.Task.DISTANT_TERRAIN, SettingsCatalog.task(SettingsCatalog.Group.DH));
        assertEquals(SettingsCatalog.Task.DISTANT_TERRAIN, SettingsCatalog.task(SettingsCatalog.Group.SSRD));
        for (var page : SettingsCatalog.pages()) {
            var tasks = page.groups().stream().map(SettingsCatalog::task).distinct().toList();
            assertEquals(1, tasks.size(), "One provider page cannot silently discard another task: " + page.id());
            assertNotNull(tasks.getFirst().category);
        }
        assertEquals(SettingsCatalog.file("skyweave_compat-features.properties").id(), "skyweave_compat:features");
    }
}
