package design.inherent.skyweavecompat.dh;

import java.io.File;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SqlitePathsTest {
    private static File file(int length) {
        var root = new File(System.getProperty("java.io.tmpdir")).getAbsoluteFile();
        return new File(root, "x".repeat(length - root.getPath().length() - 1));
    }
    private static String plain(File file) { return "jdbc:dh_sqlite:" + file.getAbsolutePath(); }

    @Test void journalAndTerminatingNullDetermineTheWindowsBoundary() {
        var safe = file(251); var longPath = file(252);
        assertEquals(251, safe.getAbsolutePath().length());
        assertEquals(plain(safe), SqlitePaths.forPlatform(plain(safe), safe, true));
        String expected = File.separatorChar == '\\'
                ? SqlitePaths.driveUri(longPath.getAbsolutePath()) : longPath.toURI().toASCIIString();
        assertEquals("jdbc:dh_sqlite:" + expected + "?vfs=win32-longpath",
                SqlitePaths.forPlatform(plain(longPath), longPath, true));
    }
    @Test void extendedDriveUriPreservesThePathAndHasNoRawQuestionMark() {
        var path = "D:\\world #1\\a+b % 雪.sqlite";
        var uri = SqlitePaths.driveUri(path);
        assertTrue(uri.startsWith("file:%5C%5C%3F%5CD%3A%5C"));
        assertFalse(uri.contains("?"));
        assertFalse(uri.contains("+"));
        assertEquals("\\\\?\\" + path, java.net.URLDecoder.decode(uri.substring(5), java.nio.charset.StandardCharsets.UTF_8));
    }

    @Test void keepForeignConnectionChoicesAndNonWindowsPaths() {
        var path = file(400);
        assertEquals(plain(path), SqlitePaths.forPlatform(plain(path), path, false));
        for (String original : new String[]{"jdbc:sqlite:" + path, "jdbc:dh_sqlite::memory:", "jdbc:other:" + path,
                plain(path) + "?mode=ro", "jdbc:dh_sqlite:file:test?vfs=custom", "jdbc:dh_sqlite:relative.db"}) {
            assertEquals(original, SqlitePaths.forPlatform(original, path, true));
        }
        assertEquals("jdbc:dh_sqlite::memory:", SqlitePaths.forPlatform("jdbc:dh_sqlite::memory:", null, true));
    }
    @Test void escapeNamesWithoutChangingTheFileOrLogicalWorldKey() {
        var path = new File(file(250), "long path # % & 雪.sqlite");
        var before = path.getAbsolutePath();
        var connection = SqlitePaths.forPlatform(plain(path), path, true);
        assertTrue(connection.contains("%23")); assertTrue(connection.contains("%25"));
        assertTrue(connection.endsWith("?vfs=win32-longpath")); assertFalse(connection.contains("longpath-none"));
        assertEquals(before, path.getAbsolutePath());
    }
}
