/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.bootstrap;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

/** The loader and game layers share this library instance, not independently loaded feature files. */
public final class BootstrapStartup {
    private static StartupSnapshot captured;

    private BootstrapStartup() {}

    public static synchronized StartupSnapshot capture(Path root) throws IOException {
        String catalog;
        try (var input = BootstrapStartup.class.getResourceAsStream("startup-defaults.properties")) {
            if (input == null) throw new IOException("Missing generated startup catalog");
            byte[] bytes = input.readNBytes(StartupInput.LIMIT + 1);
            if (bytes.length > StartupInput.LIMIT) throw new IOException("Generated startup catalog exceeds 128 KiB");
            catalog = StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        }
        if (captured == null) captured = StartupSnapshot.capture(root, catalog);
        else if (!captured.matches(root, catalog))
            throw new IOException("Conflicting early startup configuration contexts");
        return captured;
    }

    public static synchronized Optional<Map<String, Boolean>> materialize(Path root, String catalog) throws IOException {
        return captured == null ? Optional.empty() : Optional.of(captured.materialize(root, catalog));
    }
}
