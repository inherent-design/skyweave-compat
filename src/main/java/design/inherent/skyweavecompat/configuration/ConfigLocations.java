package design.inherent.skyweavecompat.configuration;

import design.inherent.skyweavecompat.bootstrap.StartupLayout;
import java.io.IOException;
import java.nio.file.Path;

/** Public physical locations; the early loader uses the same read-only location policy. */
public final class ConfigLocations {
    public static final String DIRECTORY = StartupLayout.DIRECTORY;
    private ConfigLocations() {}
    public static Path ownedDirectory(Path root) { return StartupLayout.ownedDirectory(root); }
    public static Path directory(Path root, String filename) { return StartupLayout.directory(root, filename); }
    public static String registeredName(String filename) { return StartupLayout.registeredName(filename); }
    public static Path file(Path root, String filename) { return StartupLayout.file(root, filename); }
    public static Path prepare(Path root) throws IOException { return StartupLayout.prepare(root); }
}
