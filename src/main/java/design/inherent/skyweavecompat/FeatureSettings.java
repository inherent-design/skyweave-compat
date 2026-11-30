package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.configuration.ConfigFile;
import design.inherent.skyweavecompat.bootstrap.StartupInput;
import design.inherent.skyweavecompat.bootstrap.StartupSnapshot;
import design.inherent.skyweavecompat.bootstrap.BootstrapStartup;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.EnumMap;
import java.util.Map;

/** Immutable startup switches, deliberately independent of game and loader classes. */
public record FeatureSettings(Map<Feature, Boolean> values) {
    public static final String FILE = StartupSnapshot.FILE;

    public FeatureSettings { values = Map.copyOf(values); }

    public boolean enabled(Feature feature) {
        return values.getOrDefault(feature, feature.defaultEnabled);
    }

    public static FeatureSettings read(Reader reader) throws IOException {
        var properties = StartupInput.read(reader,
                java.util.Arrays.stream(Feature.values()).map(feature -> feature.key).toList());
        return from(properties);
    }

    private static FeatureSettings from(Map<String, Boolean> properties) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (Feature feature : Feature.values()) {
            Boolean value = properties.get(feature.key);
            if (value == null) continue;
            values.put(feature, value);
        }
        return new FeatureSettings(values);
    }

    /** Only actual startup consumes the early snapshot; editors retain ordinary document reads. */
    public static FeatureSettings loadStartup(Path configRoot) throws IOException {
        Path owned = design.inherent.skyweavecompat.configuration.ConfigLocations.prepare(configRoot);
        var captured = BootstrapStartup.materialize(configRoot, defaults());
        return captured.isPresent() ? from(captured.get()) : load(owned);
    }

    public static FeatureSettings load(Path configDirectory) throws IOException {
        Path path = configDirectory.resolve(FILE);
        if (!Files.exists(path)) {
            Files.createDirectories(configDirectory);
            try {
                String initial = StartupSnapshot.initialDefaults(configDirectory, defaults());
                Files.writeString(path, initial, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
            } catch (java.nio.file.FileAlreadyExistsException race) {
                // Another loader invocation supplied the authoritative file.
            }
        }
        return read(new StringReader(ConfigFile.read(path)));
    }

    public static String defaults() {
        var text = new StringBuilder("# Skyweave: Compatibility Patches adaptations. Changes require a full game/server restart.\n"
                + "# Missing dependencies leave an adaptation inactive. See docs/configuration.md.\n"
                + "# Disable terrain.preset to use only independent fixes. No world preset is selected automatically.\n");
        for (Feature feature : Feature.values())
            text.append(feature.key).append('=').append(feature.defaultEnabled).append('\n');
        return text.toString();
    }
}
