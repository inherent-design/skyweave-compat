package design.inherent.skyweavecompat.client;

import design.inherent.reform.definition.FieldPath;
import design.inherent.reform.minecraft.client.ClientEntryMetadata;
import design.inherent.reform.minecraft.client.ClientEntryFacts;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.configuration.JsonSettings;
import design.inherent.skyweavecompat.configuration.NativeSettingsPolicy;
import design.inherent.skyweavecompat.configuration.ReformDocuments;
import design.inherent.skyweavecompat.configuration.SettingsCatalog;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SettingsEntryMetadataTest {
    @Test void documentHelpDoesNotDependOnRuntimeAdmission() {
        for (var source : JsonSettings.FILES) {
            var entry = SettingsCatalog.file(source.filename());
            var help = SettingsPresentation.documentHelp(entry);
            assertInstanceOf(net.minecraft.network.chat.contents.TranslatableContents.class, help.getContents());
            assertEquals(entry.summaryKey(), ((net.minecraft.network.chat.contents.TranslatableContents) help.getContents()).getKey());
            assertEquals(0, help.getSiblings().size(), "No changing inactivity banner: " + source.filename());
        }
    }

    @Test void startupFactsFollowOriginalFeaturePathsWithoutCreatingAnotherSettingsOwner() {
        var options = SettingsEntryMetadata.startup();
        assertEquals(Feature.values().length, options.size());
        var hand = options.get(FieldPath.ROOT.field(Feature.HAND_EFFECTS.key));
        assertEquals(2, hand.facts().size());
        assertEquals(ClientEntryMetadata.Kind.APPLICABILITY, hand.facts().getFirst().kind());
        assertEquals(ClientEntryMetadata.Kind.APPLICATION_REQUIREMENT, hand.facts().getLast().kind());
        assertEquals(ClientEntryFacts.Icon.RESTART, hand.facts().getLast().icon());
        assertEquals("Restart Minecraft", hand.facts().getLast().text().getString());
        assertFalse(options.containsKey(ReformDocuments.path(Feature.HAND_EFFECTS.key)),
                "Startup feature names are literal field keys, not nested paths");
    }

    @Test void worldPolicyUsesSameDefinitionAndFieldPathsButDifferentApplicationRequirement() {
        var source = JsonSettings.find("skyweave_compat-wayfinder.json");
        var local = SettingsEntryMetadata.json(source, false);
        var world = SettingsEntryMetadata.json(source, true);
        assertEquals(local.keySet(), world.keySet());
        var path = ReformDocuments.path(source.fields().getFirst().key());
        assertEquals("Reopen the world or server", local.get(path).facts().getLast().text().getString());
        assertTrue(world.get(path).facts().getLast().text().getString().endsWith("metadata.world_apply"));
        assertEquals("Server", world.get(path).facts().getFirst().text().getString());
    }

    @Test void everyJsonCaptionTargetsAnActualDeclaredEntryIncludingCollectionFields(@org.junit.jupiter.api.io.TempDir java.nio.file.Path root) {
        int collections = 0;
        for (var source : JsonSettings.FILES) {
            var definition = design.inherent.skyweavecompat.configuration.ReformJsonStore.map(root, source).schema();
            var metadata = SettingsEntryMetadata.json(source, false);
            assertEquals(source.fields().size(), metadata.size(), source.filename());
            for (var path : metadata.keySet()) {
                var type = assertDoesNotThrow(() -> design.inherent.reform.edit.DraftTypes.declaredAt(definition.type(), path),
                        source.filename() + " " + path);
                if (type.shape() instanceof design.inherent.reform.value.ValueShape.Sequence) collections++;
            }
        }
        assertTrue(collections > 0, "List settings require the same applicability and timing facts as scalar settings");
        assertTrue(SettingsEntryMetadata.json(JsonSettings.find("skyweave_compat-wayfinder.json"), true)
                .containsKey(FieldPath.ROOT.field("blockedBlocks")));
        assertFalse(java.nio.file.Files.exists(root.resolve("skyweave")), "Metadata declarations must not materialize settings");
    }

    @Test void originalCatalogTimingSurvivesCoarseOwnerManagedEffectMapping() {
        assertEquals(NativeSettingsPolicy.timing(SettingsCatalog.Timing.IMMEDIATE),
                NativeSettingsPolicy.timing(SettingsCatalog.Timing.UNVERIFIED));
        var source = JsonSettings.find("skyweave_compat-hoofprint.json");
        var options = SettingsEntryMetadata.json(source, false);
        var opening = options.get(FieldPath.ROOT.field("zoomInitial")).facts().getLast();
        var range = options.get(FieldPath.ROOT.field("zoomMinimum")).facts().getLast();
        assertTrue(opening.text().getString().endsWith("requirement.new_view"));
        assertEquals("Immediate", range.text().getString());
        assertNotEquals(opening.text(), range.text());
    }
}
