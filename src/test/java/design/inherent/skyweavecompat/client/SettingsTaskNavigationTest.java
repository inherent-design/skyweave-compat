package design.inherent.skyweavecompat.client;

import design.inherent.reform.definition.DocumentId;
import design.inherent.reform.definition.FieldPath;
import design.inherent.reform.minecraft.client.ClientWorkflowLayout;
import design.inherent.reform.presentation.FormSelection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SettingsTaskNavigationTest {
    @Test void taskDestinationRetainsAllOriginalPlacementsAndOwners() {
        var path = List.of(new ClientWorkflowLayout.Category(DocumentId.parse("test:harvesting"),
                Component.literal("Harvesting and cooking"), Component.empty()));
        var crop = placement("crops", "features", "rightclickharvest.expanded_crops");
        var sickle = placement("sickle", "features", "kaleidoscope_cookery.disable_sickle");
        var file = placement("food", "cookery", "food");
        var declared = List.of(new ClientWorkflowLayout.Group(path, List.of(crop), List.of()),
                new ClientWorkflowLayout.Group(path, List.of(sickle, file), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ClientWorkflowLayout(declared, List.of()));
        var merged = ClientSettingsMenus.coalesce(declared);
        assertDoesNotThrow(() -> new ClientWorkflowLayout(merged, List.of()));
        assertEquals(1, merged.size());
        assertEquals(List.of(crop, sickle, file), merged.getFirst().placements());
        assertSame(crop, merged.getFirst().placements().getFirst());
        assertEquals(ClientWorkflowLayout.GroupNavigation.GROUPED, merged.getFirst().navigation(),
                "The API migration must retain mod/host/feature navigation");
        assertEquals(crop.route(), sickle.route(), "The startup document must remain shared");
        assertNotEquals(crop.route(), file.route(), "The native file retains its own owner");
    }

    @Test void nativeModHostRoutesCoverEverySwitchOnceAndKeepOriginalDocumentOwners() {
        var catalog = design.inherent.skyweavecompat.configuration.IntegrationCatalog.load();
        var forms = new java.util.LinkedHashMap<String, design.inherent.reform.minecraft.client.ClientForm>();
        for (var file : design.inherent.skyweavecompat.configuration.SettingsCatalog.FILES)
            forms.put(file.filename(), unavailableId(DocumentId.parse(file.id())));
        var groups = ClientSettingsMenus.integrationGroups(catalog, forms, ignored -> List.of(), entry -> Component.literal(entry.id()));
        assertDoesNotThrow(() -> new ClientWorkflowLayout(groups, List.of()));
        var actual = new java.util.HashSet<String>();
        for (var group : groups) {
            assertEquals(2, group.path().size(), "Only mod and host precede the original field/file leaf");
            assertTrue(group.path().getFirst().id().path().startsWith("catalog/mod/"));
            for (var placement : group.placements()) {
                assertFalse(placement.id().path().startsWith("documents/"));
                if (!placement.id().path().startsWith("features/")) continue;
                String key = placement.id().path().substring("features/".length());
                assertTrue(actual.add(key), "Each switch has one native route");
                var entry = catalog.entry(key);
                assertEquals("catalog/mod/" + entry.primary(), group.path().getFirst().id().path());
                assertEquals("catalog/mod/" + entry.primary() + "/" + entry.host().id(), group.path().getLast().id().path());
                assertEquals(DocumentId.parse("skyweave_compat:features"), placement.route());
                assertEquals(FieldPath.ROOT.field(key), assertInstanceOf(FormSelection.Subtree.class, placement.selection()).path());
                assertEquals("skyweave_compat.settings.fixes", ((net.minecraft.network.chat.contents.TranslatableContents)
                        placement.section().orElseThrow().title().getContents()).getKey());
            }
        }
        assertEquals(java.util.Arrays.stream(design.inherent.skyweavecompat.Feature.values())
                .map(feature -> feature.key).collect(java.util.stream.Collectors.toSet()), actual);
        for (var file : design.inherent.skyweavecompat.configuration.SettingsCatalog.FILES) {
            if (file.filename().equals(design.inherent.skyweavecompat.FeatureSettings.FILE)) continue;
            assertEquals(1, groups.stream().flatMap(group -> group.placements().stream())
                    .filter(item -> item.route().toString().equals(file.id())).count(), "Reduced fixture keeps one original file route: " + file.id());
        }
    }

    @Test void clientPreferencesDoNotMoveTheServerSwitchOrCreateAnotherDocument() {
        var catalog = design.inherent.skyweavecompat.configuration.IntegrationCatalog.load();
        var forms = new java.util.LinkedHashMap<String, design.inherent.reform.minecraft.client.ClientForm>();
        for (var file : design.inherent.skyweavecompat.configuration.SettingsCatalog.FILES)
            forms.put(file.filename(), unavailableId(DocumentId.parse(file.id())));
        var groups = ClientSettingsMenus.integrationGroups(catalog, forms, ignored -> List.of(), entry -> Component.literal(entry.id()));
        var preferences = groups.stream().filter(group -> group.placements().stream()
                .anyMatch(item -> item.route().toString().equals("skyweave_compat:wayfinder_client"))).findFirst().orElseThrow();
        var startup = groups.stream().filter(group -> group.placements().stream()
                .anyMatch(item -> item.id().path().equals("features/navigation.wayfinder"))).findFirst().orElseThrow();
        assertTrue(preferences.path().getLast().id().path().endsWith("/client"));
        assertTrue(startup.path().getLast().id().path().endsWith("/server"));
        assertNotEquals(preferences.placements().getFirst().route(), startup.placements().getFirst().route());
    }

    private static design.inherent.reform.minecraft.client.ClientForm unavailableId(DocumentId route) {
        return design.inherent.reform.minecraft.client.ClientForm.of(route, Component.literal(route.toString()),
                () -> new design.inherent.reform.minecraft.client.ClientForm.Availability(false, false, Component.literal("Fixture")),
                parent -> { throw new UnsupportedOperationException("Layout construction must not open an editor"); }, Optional.empty());
    }

    private static design.inherent.reform.minecraft.client.ClientForm unavailable(String route) {
        return design.inherent.reform.minecraft.client.ClientForm.of(DocumentId.parse("test:" + route),
                Component.literal(route), () -> new design.inherent.reform.minecraft.client.ClientForm.Availability(false, false, Component.literal("Fixture")),
                parent -> { throw new UnsupportedOperationException("No fixture editor should open"); }, Optional.empty());
    }

    @Test void inconsistentDestinationMeaningIsRefusedRatherThanSilentlyOverwritten() {
        var id = DocumentId.parse("test:task");
        var a = new ClientWorkflowLayout.Category(id, Component.literal("Harvesting"), Component.empty());
        var b = new ClientWorkflowLayout.Category(id, Component.literal("Combat"), Component.empty());
        assertThrows(IllegalArgumentException.class, () -> ClientSettingsMenus.coalesce(List.of(
                new ClientWorkflowLayout.Group(List.of(a), List.of(placement("a", "features", "a")), List.of()),
                new ClientWorkflowLayout.Group(List.of(b), List.of(placement("b", "features", "b")), List.of()))));
    }

    private static ClientWorkflowLayout.Placement placement(String id, String route, String field) {
        return new ClientWorkflowLayout.Placement(DocumentId.parse("test:" + id), DocumentId.parse("test:" + route),
                Component.literal(id), new FormSelection.Subtree(FieldPath.ROOT.field(field)), Component.empty(), Set.of());
    }
}
