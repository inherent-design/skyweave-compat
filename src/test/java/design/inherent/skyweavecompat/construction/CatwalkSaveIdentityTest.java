package design.inherent.skyweavecompat.construction;

import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CatwalkSaveIdentityTest {
    @TempDir Path world;

    @Test void unrelatedWorldNeedsNoBridgeAndIsNotMarked() throws Exception {
        CatwalkSaveIdentity.prepare(world, false);
        assertFalse(Files.exists(world.resolve(CatwalkSaveIdentity.FILE)));
    }

    @Test void bridgeAdmissionAndReopenKeepExactMarkerAndForeignData() throws Exception {
        Files.writeString(world.resolve("foreign.dat"), "retained");
        CatwalkSaveIdentity.prepare(world, true);
        var marker = world.resolve(CatwalkSaveIdentity.FILE);
        var original = Files.readString(marker); var time = FileTime.fromMillis(1234567);
        Files.setLastModifiedTime(marker, time);
        CatwalkSaveIdentity.prepare(world, true);
        assertEquals(original, Files.readString(marker)); assertEquals(time, Files.getLastModifiedTime(marker));
        assertEquals("retained", Files.readString(world.resolve("foreign.dat")));
        var refusal = assertThrows(IOException.class, () -> CatwalkSaveIdentity.prepare(world, false));
        assertTrue(refusal.getMessage().contains("Restore"));
        assertEquals(original, Files.readString(marker)); assertEquals(time, Files.getLastModifiedTime(marker));
    }

    @Test void corruptFutureDuplicateAndOversizedIdentitiesAreNeverReplaced() throws Exception {
        var path = world.resolve(CatwalkSaveIdentity.FILE);
        for (String value : new String[]{"{}", "[]", "null", "broken", " ".repeat(4097),
                "{\"schema\":2,\"content\":\"" + CatwalkSaveIdentity.CONTENT + "\"}",
                "{\"schema\":1,\"content\":\"future\"}",
                "{\"schema\":1,\"schema\":1,\"content\":\"" + CatwalkSaveIdentity.CONTENT + "\"}"}) {
            Files.writeString(path, value);
            assertThrows(IOException.class, () -> CatwalkSaveIdentity.prepare(world, true));
            assertEquals(value, Files.readString(path));
        }
    }

    @Test void linkedOrNonFileIdentityCannotOverwriteItsTarget() throws Exception {
        var target = world.resolve("target"); Files.writeString(target, "retained");
        var marker = world.resolve(CatwalkSaveIdentity.FILE); Files.createSymbolicLink(marker, target);
        assertThrows(IOException.class, () -> CatwalkSaveIdentity.prepare(world, true));
        assertEquals("retained", Files.readString(target)); Files.delete(marker); Files.createDirectory(marker);
        assertThrows(IOException.class, () -> CatwalkSaveIdentity.prepare(world, true));
    }

    @Test void catalogueContainsOnlyTheSelectedTenStableIds() {
        assertEquals(10, CatwalkSaveIdentity.BLOCKS.size());
        assertEquals(10, new java.util.HashSet<>(CatwalkSaveIdentity.BLOCKS).size());
        assertTrue(CatwalkSaveIdentity.BLOCKS.contains("skyweave_compat:gold_support_wedge"));
        assertTrue(CatwalkSaveIdentity.BLOCKS.contains("skyweave_compat:netherite_catwalk_stairs"));
        assertFalse(CatwalkSaveIdentity.BLOCKS.stream().anyMatch(id -> id.contains("sheet") || id.contains("door")));
    }
}
