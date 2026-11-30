/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.bootstrap;

import java.io.IOException;
import java.io.Reader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/** Shared startup input rules, independent of game, loader, and optional provider classes. */
public final class StartupInput {
    public static final int LIMIT = 131072;

    private StartupInput() {}

    public static Map<String, Boolean> read(Reader reader, Collection<String> keys) throws IOException {
        return select(properties(reader), keys);
    }

    /** The generated catalog is authoritative for early defaults, not a second handwritten key list. */
    public static Map<String, Boolean> catalog(Reader reader) throws IOException {
        var properties = properties(reader);
        return select(properties, java.util.List.copyOf(properties.stringPropertyNames()));
    }

    private static Properties properties(Reader reader) throws IOException {
        var properties = new Properties() {
            @Override public synchronized Object put(Object key, Object value) {
                if (containsKey(key)) throw new IllegalArgumentException("Duplicate feature setting: " + key);
                return super.put(key, value);
            }
        };
        properties.load(reader);
        return properties;
    }

    private static Map<String, Boolean> select(Properties properties, Collection<String> keys) {
        var values = new LinkedHashMap<String, Boolean>();
        for (String key : keys) {
            String value = (String) properties.remove(key);
            if (value == null) continue;
            if (!value.equals("true") && !value.equals("false"))
                throw new IllegalArgumentException(key + " must be true or false");
            values.put(key, Boolean.parseBoolean(value));
        }
        if (!properties.isEmpty()) throw new IllegalArgumentException("Unknown feature settings: " + properties.keySet());
        return Map.copyOf(values);
    }

    /** Reads only a bounded regular file; does not prepare directories or publish defaults. */
    public static String readFile(Path path) throws IOException {
        if (path.getFileName() == null) throw new IOException("Expected a configuration filename");
        String name = path.getFileName().toString();
        if (!name.matches("[a-zA-Z0-9_.-]{1,128}") || name.equals(".") || name.equals(".."))
            throw new IOException("Expected a catalogued configuration filename");
        Path directory = path.toAbsolutePath().getParent();
        if (Files.isSymbolicLink(directory) || !Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Configuration directory must be a regular local directory");
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(path))
            throw new IOException("Configuration must be a regular local file");
        byte[] bytes;
        try (var input = Files.newInputStream(path)) { bytes = input.readNBytes(LIMIT + 1); }
        if (bytes.length > LIMIT) throw new IOException("Configuration exceeds 128 KiB");
        try { return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString(); }
        catch (CharacterCodingException invalid) { throw new IOException("Configuration is not valid UTF-8", invalid); }
    }
}
