package design.inherent.skyweavecompat.parachutist;

import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.net.URI;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ResourcePackDigestTest {
    @TempDir Path temporary;
    private static final String EXPECTED = "f11901107620fa944ed33e519c224b19b468e30660b145a445d23f505e2f92e8";

    private void populate(Path root) throws IOException {
        Files.createDirectories(root.resolve("data/fixture/recipe"));
        Files.writeString(root.resolve("data/fixture/recipe/test.json"), "{\"result\":1}");
        Files.writeString(root.resolve("pack.mcmeta"), "{}");
    }

    @Test void directoryAndJarFilesystemMatchTheAuthoringDigest() throws IOException {
        Path directory = temporary.resolve("directory");
        populate(directory);
        assertEquals(EXPECTED, ResourcePackDigest.sha256(directory));
        Path jar = temporary.resolve("resources.jar");
        try (var filesystem = FileSystems.newFileSystem(URI.create("jar:" + jar.toUri()), Map.of("create", "true"))) {
            Path embedded = filesystem.getPath("/packs/fixture");
            populate(embedded);
            assertEquals(EXPECTED, ResourcePackDigest.sha256(embedded));
        }
    }

    @Test void changedMissingAndExtraResourcesCannotReuseTheQualifiedDigest() throws IOException {
        Path root = temporary.resolve("pack");
        populate(root);
        Files.writeString(root.resolve("pack.mcmeta"), "{\"changed\":true}");
        assertNotEquals(EXPECTED, ResourcePackDigest.sha256(root));
        Files.delete(root.resolve("pack.mcmeta"));
        assertNotEquals(EXPECTED, ResourcePackDigest.sha256(root));
        populate(root);
        Files.writeString(root.resolve("extra.json"), "{}");
        assertNotEquals(EXPECTED, ResourcePackDigest.sha256(root));
    }

    @Test void absentRootsAndSymbolicLinksAreRefused() throws IOException {
        assertThrows(IOException.class, () -> ResourcePackDigest.sha256(temporary.resolve("absent")));
        Path root = temporary.resolve("pack");
        populate(root);
        Files.createSymbolicLink(root.resolve("linked.json"), root.resolve("pack.mcmeta"));
        assertThrows(IOException.class, () -> ResourcePackDigest.sha256(root));
        Path linkedRoot = temporary.resolve("linked-root");
        Files.createSymbolicLink(linkedRoot, root);
        assertThrows(IOException.class, () -> ResourcePackDigest.sha256(linkedRoot));
    }
}
