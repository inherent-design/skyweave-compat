package design.inherent.skyweavecompat.dh;

import java.io.File;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Keep native cache identity and locking while admitting Windows database sidecar paths. */
public final class SqlitePaths {
    private static final boolean WINDOWS = System.getProperty("os.name", "").startsWith("Windows");
    private static final String PREFIX = "jdbc:dh_sqlite:";
    private static final int MAX_PATH = 260;
    private static final int JOURNAL_SUFFIX = "-journal".length();

    private SqlitePaths() {}

    public static String connection(String original, File database) {
        return forPlatform(original, database, WINDOWS);
    }

    static String forPlatform(String original, File database, boolean windows) {
        if (!windows || database == null) return original;
        String absolute = database.getAbsolutePath();
        // DH's ordinary file-backed connection only. Preserve explicit URI/VFS/read-only/memory choices.
        if (!original.equals(PREFIX + absolute) || (long) absolute.length() + JOURNAL_SUFFIX < MAX_PATH) return original;
        // The VFS extends SQLite's buffer. Win32 also needs an extended name on hosts
        // without long-path awareness. Never reinterpret device, UNC or relative paths.
        String uri = database.getAbsoluteFile().toURI().toASCIIString();
        if (absolute.matches("[A-Za-z]:\\\\.*") && database.toPath().toAbsolutePath().normalize().toString().equals(absolute)) {
            uri = driveUri(absolute);
        }
        return PREFIX + uri + "?vfs=win32-longpath";
    }

    static String driveUri(String absolute) {
        // Escape the prefix as data so only the VFS selector starts a query.
        return "file:" + URLEncoder.encode("\\\\?\\" + absolute, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
