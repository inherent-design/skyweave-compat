package design.inherent.skyweavecompat.client;

import design.inherent.reform.definition.DocumentId;
import design.inherent.reform.definition.FieldPath;
import design.inherent.reform.minecraft.client.ClientWorkflowLayout;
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
        assertEquals(crop.route(), sickle.route(), "The startup document must remain shared");
        assertNotEquals(crop.route(), file.route(), "The native file retains its own owner");
    }

    @Test void independentDocumentsKeepSeparateDestinationsWithinTheirTask() {
        var path = List.of(new ClientWorkflowLayout.Category(DocumentId.parse("test:task"),
                Component.literal("Maps"), Component.empty()));
        var a = placement("a", "features", "a");
        var b = placement("b", "features", "b");
        var file = placement("file", "preferences", "value");
        var groups = List.of(new ClientWorkflowLayout.Group(path, List.of(a, file), List.of()),
                new ClientWorkflowLayout.Group(path, List.of(b), List.of()));
        var forms = List.of(unavailable("features"), unavailable("preferences"));
        var composed = ClientSettingsMenus.coalesce(ClientSettingsMenus.documentDestinations(groups, forms));
        assertDoesNotThrow(() -> new ClientWorkflowLayout(composed, List.of()));
        assertEquals(2, composed.size());
        assertEquals(List.of(a, b), composed.getFirst().placements());
        assertEquals(List.of(file), composed.getLast().placements());
        assertEquals(path.getFirst(), composed.getFirst().path().getFirst());
        assertNotEquals(composed.getFirst().path().getLast().id(), composed.getLast().path().getLast().id());
        assertTrue(composed.stream().allMatch(group -> group.placements().stream().map(ClientWorkflowLayout.Placement::route).distinct().count() == 1));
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
                Component.literal(id), Optional.of(FieldPath.ROOT.field(field)), Component.empty(), Set.of());
    }
}
