/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.parachutist;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;

/** Content identity independent of ZIP metadata and the mod file's filesystem provider. */
public final class ResourcePackDigest {
    private ResourcePackDigest() {}

    public static String sha256(Path root) throws IOException {
        if (Files.isSymbolicLink(root) || !Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Conditional resource pack is not a directory");
        var digest = digest();
        try (var paths = Files.walk(root)) {
            for (var path : paths.sorted(Comparator.comparing(value -> name(root, value))).toList()) {
                if (Files.isSymbolicLink(path)) throw new IOException("Conditional resource pack contains a symbolic link");
                if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) continue;
                if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    throw new IOException("Conditional resource pack contains a non-file entry");
                String name = name(root, path);
                if (!name.matches("[A-Za-z0-9_./-]+")) throw new IOException("Invalid conditional resource path");
                var fileDigest = digest();
                try (var input = Files.newInputStream(path)) {
                    byte[] buffer = new byte[8192];
                    for (int count; (count = input.read(buffer)) != -1;) fileDigest.update(buffer, 0, count);
                }
                digest.update(name.getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
                digest.update(HexFormat.of().formatHex(fileDigest.digest()).getBytes(StandardCharsets.US_ASCII));
                digest.update((byte) '\n');
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static String name(Path root, Path path) { return root.relativize(path).toString().replace('\\', '/'); }
    private static MessageDigest digest() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
}
