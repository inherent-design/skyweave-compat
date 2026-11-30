/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.bootstrap;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;

/** One immutable interpretation for early transformations and ordinary startup; capture never writes. */
public final class StartupSnapshot {
    public static final String FILE = "skyweave_compat-features.properties";
    private final Path root, file;
    private final String catalogText, source;
    private final boolean firstRun;
    private final Map<String, Boolean> catalog, values;

    private StartupSnapshot(Path root, String catalogText) throws IOException {
        this.root = root.toAbsolutePath().normalize();
        Path owned = StartupLayout.validate(this.root);
        this.file = owned.resolve(FILE);
        this.catalogText = catalogText;
        this.catalog = StartupInput.catalog(new StringReader(catalogText));
        this.firstRun = !Files.exists(file, LinkOption.NOFOLLOW_LINKS);
        this.source = firstRun ? initialDefaults(owned, catalogText) : StartupInput.readFile(file);
        this.values = StartupInput.read(new StringReader(source), catalog.keySet());
    }

    public static StartupSnapshot capture(Path root, String catalogText) throws IOException {
        return new StartupSnapshot(root, catalogText);
    }

    public boolean enabled(String key) {
        if (!catalog.containsKey(key)) throw new IllegalArgumentException("Unknown startup feature: " + key);
        return values.getOrDefault(key, catalog.get(key));
    }

    public boolean matches(Path root, String catalogText) {
        return this.root.equals(root.toAbsolutePath().normalize()) && this.catalogText.equals(catalogText);
    }

    /** Normal startup publishes missing defaults only; changed authored settings refuse mixed startup. */
    public synchronized Map<String, Boolean> materialize(Path root, String catalogText) throws IOException {
        if (!matches(root, catalogText))
            throw new IOException("Early and ordinary startup configuration locations or catalogs differ; restart after resolving the installation");
        Path owned = StartupLayout.validate(this.root);
        if (firstRun) {
            if (!source.equals(initialDefaults(owned, catalogText))) throw changed();
            Files.createDirectories(owned);
            try { Files.writeString(file, source, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW); }
            catch (FileAlreadyExistsException supplied) { /* Read back without replacing another writer's file. */ }
        }
        if (!StartupInput.readFile(file).equals(source)) throw changed();
        return values;
    }

    public static String initialDefaults(Path owned, String defaults) throws IOException {
        Path village = owned.resolve("skyweave_compat-common.toml");
        if (Files.isRegularFile(village) && java.util.regex.Pattern.compile("(?m)^\\s*enabled\\s*=\\s*false\\s*(?:#.*)?$")
                .matcher(StartupInput.readFile(village)).find())
            return defaults.replace("villages.clearance=true", "villages.clearance=false");
        return defaults;
    }

    private static IOException changed() {
        return new IOException("Startup settings changed after early adapter selection; restart to use the changed values. No file was replaced.");
    }
}
