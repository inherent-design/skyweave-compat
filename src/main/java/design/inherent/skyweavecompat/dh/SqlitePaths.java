package design.inherent.skyweavecompat.dh;

import java.io.File;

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
        // OPEN_URI is enabled by the pinned driver. This native VFS retains ordinary Windows locks;
        // never select either "-none" variant. Use the platform's file-URI encoding, not manual escaping.
        return PREFIX + database.getAbsoluteFile().toURI().toASCIIString() + "?vfs=win32-longpath";
    }
}
