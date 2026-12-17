package design.inherent.skyweaveprison.state;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GenerationIdentityTest {
    @TempDir Path directory;
    @Test void firstProfileSurvivesReopenAndChangedProfileCannotRewriteIt() throws Exception {
        GenerationIdentity.verifyDirectory(directory,"a".repeat(64));var marker=directory.resolve("skyweave-prison-profile.sha256");
        var before=Files.readAllBytes(marker);GenerationIdentity.verifyDirectory(directory,"a".repeat(64));
        assertThrows(java.io.IOException.class,()->GenerationIdentity.verifyDirectory(directory,"b".repeat(64)));
        assertArrayEquals(before,Files.readAllBytes(marker));
    }
    @Test void occupiedUnmarkedTerrainCannotBeBlessed() throws Exception {
        Files.createDirectory(directory.resolve("region"));Files.write(directory.resolve("region/r.-1.0.mca"),new byte[]{1});
        assertThrows(java.io.IOException.class,()->GenerationIdentity.verifyDirectory(directory,"a".repeat(64)));
        assertFalse(Files.exists(directory.resolve("skyweave-prison-profile.sha256")));
    }
    @Test void markerSymlinkIsNotFollowedOrReplaced() throws Exception {
        var outside=directory.resolve("original");Files.writeString(outside,"a".repeat(64)+"\n");
        try{Files.createSymbolicLink(directory.resolve("skyweave-prison-profile.sha256"),outside);}catch(UnsupportedOperationException|java.nio.file.FileSystemException unsupported){org.junit.jupiter.api.Assumptions.abort("Host cannot create symlinks");}
        assertThrows(java.io.IOException.class,()->GenerationIdentity.verifyDirectory(directory,"a".repeat(64)));
        assertEquals("a".repeat(64)+"\n",Files.readString(outside));
    }
}
