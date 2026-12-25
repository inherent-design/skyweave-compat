package design.inherent.skyweavecompat.dh;

import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Comparator;

/** Original pinned JNI driver, real journals/WAL, locking, and reopen; Windows must run on Windows. */
public final class SqlitePathProbe {
    public static void main(String[] args) throws Exception {
        var report = new JsonObject();
        var root = Files.createTempDirectory("skyweave-sqlite-path-");
        boolean passed = false;
        try {
            Class<?> driver = Class.forName("dh_sqlite.JDBC");
            report.addProperty("driverOrigin", driver.getProtectionDomain().getCodeSource().getLocation().toString());
            boolean windows = System.getProperty("os.name").startsWith("Windows");
            report.addProperty("windows", windows);
            report.addProperty("scope", windows ? "Actual Windows native long-path URI/journal/WAL/locking and reopen"
                    : "Actual host JNI URI/journal/WAL/locking mechanics; NOT Windows native path qualification");
            var folder = root;
            for (int i = 0; i < 5; i++) folder = folder.resolve("x".repeat(56) + i);
            folder = Files.createDirectories(folder.resolve("space # % 雪"));
            var database = folder.resolve("DistantHorizons.sqlite").toFile();
            String plain = "jdbc:dh_sqlite:" + database.getAbsolutePath();
            String windowsUrl = SqlitePaths.forPlatform(plain, database, true);
            check(!plain.equals(windowsUrl) && windowsUrl.endsWith("?vfs=win32-longpath"), "Long-path URL not selected");
            report.addProperty("databasePathCharacters", database.getAbsolutePath().length());
            report.addProperty("journalPathCharacters", database.getAbsolutePath().length() + 8);
            try (var connection = DriverManager.getConnection(plain); var statement = connection.createStatement()) {
                statement.execute("CREATE TABLE original_witness(value INTEGER)");
                report.addProperty("originalSucceeded", true);
            } catch (SQLException failure) {
                report.addProperty("originalSucceeded", false); report.addProperty("originalError", failure.toString());
                if (!windows) throw failure;
            }
            if (!windows) {
                try (var ignored = DriverManager.getConnection(windowsUrl)) {
                    throw new AssertionError("Windows-only VFS unexpectedly accepted by this host");
                } catch (SQLException expected) {
                    check(expected.getMessage().contains("no such vfs"), "URI parameter did not select the actual VFS: " + expected);
                    report.addProperty("nativeVfsParameterObserved", true);
                }
            }
            // Only this host control substitutes its own native VFS. Production always uses win32-longpath.
            String url = windows ? SqlitePaths.connection(plain, database) : windowsUrl.replace("win32-longpath", "unix");
            try (var connection = DriverManager.getConnection(url); var statement = connection.createStatement()) {
                statement.execute("PRAGMA journal_mode=DELETE");
                statement.execute("CREATE TABLE repaired_witness(value INTEGER)");
                statement.execute("INSERT INTO repaired_witness VALUES(1)");
                connection.setAutoCommit(false);
                statement.execute("UPDATE repaired_witness SET value=3");
                boolean journal = Files.exists(Path.of(database.getAbsolutePath() + "-journal"));
                check(journal, "Native rollback journal was not created at the original database path");
                report.addProperty("nativeRollbackJournalPresent", journal);
                connection.rollback(); connection.setAutoCommit(true);
                try (var rows = statement.executeQuery("PRAGMA journal_mode=WAL")) {
                    check(rows.next() && rows.getString(1).equalsIgnoreCase("wal"), "Native WAL mode not enabled");
                }
                statement.execute("PRAGMA busy_timeout=0");
                connection.setAutoCommit(false);
                statement.execute("UPDATE repaired_witness SET value=2");
                boolean wal = Files.exists(Path.of(database.getAbsolutePath() + "-wal"));
                check(wal, "Native WAL was not created at the original database path");
                report.addProperty("nativeWalPresent", wal);
                try (var competing = DriverManager.getConnection(url); var second = competing.createStatement()) {
                    second.execute("PRAGMA busy_timeout=0");
                    try {
                        second.execute("UPDATE repaired_witness SET value=99");
                        throw new AssertionError("Competing native write ignored the database lock");
                    } catch (SQLException expected) {
                        check(expected.getErrorCode() == 5 || expected.getErrorCode() == 6, "Unexpected competing write failure: " + expected);
                        report.addProperty("nativeLockPreserved", true);
                    }
                }
                connection.commit();
            }
            try (var connection = DriverManager.getConnection(url); var statement = connection.createStatement()) {
                try (var rows = statement.executeQuery("SELECT value FROM repaired_witness")) {
                    check(rows.next() && rows.getInt(1) == 2 && !rows.next(), "Saved value differs on native reopen");
                }
                try (var rows = statement.executeQuery("PRAGMA integrity_check")) {
                    check(rows.next() && rows.getString(1).equals("ok"), "Native database integrity check failed");
                }
            }
            check(database.isFile(), "Original physical database path changed");
            report.addProperty("samePhysicalDatabaseReopened", true);
            report.addProperty("passed", true); passed = true;
        } catch (Throwable failure) {
            report.addProperty("passed", false); report.addProperty("error", failure.toString());
            report.addProperty("retainedFailureRoot", root.toString()); throw failure;
        } finally {
            if (args.length == 1) {
                var destination = Path.of(args[0]); Files.createDirectories(destination.toAbsolutePath().getParent());
                Files.writeString(destination, report.toString() + "\n");
            }
            System.out.println("DH_SQLITE_PATH_OBSERVATION " + report);
            if (passed) try (var paths = Files.walk(root)) {
                for (var path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
