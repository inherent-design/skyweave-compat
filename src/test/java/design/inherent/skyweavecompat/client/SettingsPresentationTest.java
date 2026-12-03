package design.inherent.skyweavecompat.client;

import design.inherent.skyweavecompat.NeighborConfig;
import design.inherent.skyweavecompat.configuration.JsonSettings;
import design.inherent.skyweavecompat.configuration.NativeFields;
import design.inherent.skyweavecompat.configuration.NativeSettingsPolicy;
import design.inherent.skyweavecompat.configuration.ReformDocuments;
import design.inherent.skyweavecompat.configuration.ReformJsonStore;
import design.inherent.skyweavecompat.configuration.SettingsCatalog;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class SettingsPresentationTest {
    @Test void jsonFieldTextBindsActualScalarAndCollectionPathsWithoutStructuralSections(@TempDir Path root) {
        int collections = 0;
        for (var source : JsonSettings.FILES) {
            var definition = ReformJsonStore.map(root, source).definition();
            var presentation = SettingsPresentation.json(source);
            assertTrue(presentation.catalog().sections().isEmpty(), source.filename());
            assertEquals(source.fields().size(), presentation.fieldText().size(), source.filename());
            assertDoesNotThrow(() -> presentation.requireCompatible(definition.type()), source.filename());
            var entry = SettingsCatalog.file(source.filename());
            for (var field : source.fields()) {
                var path = ReformDocuments.path(field.key());
                var text = presentation.fieldText(path).orElseThrow();
                assertEquals("skyweave_compat.settings.field." + entry.help() + "." + field.key(), text.translationKey());
                assertEquals(text.translationKey() + ".help", text.helpTranslationKey());
                if (design.inherent.reform.edit.DraftTypes.declaredAt(definition.type(), path).shape()
                        instanceof design.inherent.reform.value.ValueShape.Sequence) collections++;
            }
        }
        assertTrue(collections > 0);
        assertFalse(Files.exists(root.resolve("skyweave")), "Presentation must not create settings files");
    }

    @Test void nativeFieldTextRetainsExactPathsAndSupplementalWorldIdentityHelp() {
        var entry = SettingsCatalog.file("skyweave_compat-common.toml");
        var fields = NativeFields.collect(NeighborConfig.SPEC);
        var presentation = SettingsPresentation.nativeFields(entry, fields);
        assertTrue(presentation.catalog().sections().isEmpty());
        assertEquals(fields.size(), presentation.fieldText().size());
        for (var field : fields) {
            var text = presentation.fieldText(NativeSettingsPolicy.path(field)).orElseThrow();
            assertFalse(text.label().isBlank());
            assertTrue(text.supplementalHelp().contains("skyweave_compat.settings.villages.saved_identity"));
        }
    }
}
