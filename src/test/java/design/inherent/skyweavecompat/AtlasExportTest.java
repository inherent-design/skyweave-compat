package design.inherent.skyweavecompat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class AtlasExportTest {
    @Test void failedEncodingKeepsOnlyEarlierCompleteSurvey(@TempDir Path root) throws IOException {
        var dir = root.resolve("debug");
        var file = AtlasExport.save(dir, Map.of("format", "island-atlas/1"));
        assertTrue(file.toString().endsWith(".atlas.json"));
        assertThrows(IllegalArgumentException.class, () -> AtlasExport.save(dir, Map.of("x", Double.NaN)));
        try (var entries = Files.list(dir)) {
            assertEquals(List.of(file), entries.toList());
        }
    }

    @Test void refuseRedirectedPrivateOutput(@TempDir Path root) throws IOException {
        var target = Files.createDirectory(root.resolve("other"));
        var link = root.resolve("debug");
        try {
            Files.createSymbolicLink(link, target);
        } catch (IOException | UnsupportedOperationException unavailable) {
            assumeTrue(false, "Symbolic links unavailable on this host");
        }
        assertThrows(IOException.class, () -> AtlasExport.save(link, Map.of()));
        try (var entries = Files.list(target)) {
            assertEquals(0, entries.count());
        }
    }
}
