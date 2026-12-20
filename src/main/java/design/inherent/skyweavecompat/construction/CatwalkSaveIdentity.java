package design.inherent.skyweavecompat.construction;

import design.inherent.skyweavecompat.configuration.ConfigJson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

/** A save admitted to registered bridge content cannot silently reopen without its content owner. */
public final class CatwalkSaveIdentity {
    public static final String FILE = "skyweave-catwalk-bridge.json";
    public static final String CONTENT = "dnd-deco-gold-netherite-v1";
    public static final List<String> MATERIALS = List.of("gold", "netherite");
    public static final List<String> FORMS = List.of("catwalk", "catwalk_railing", "catwalk_stairs", "support", "support_wedge");
    public static final List<String> BLOCKS = MATERIALS.stream().flatMap(material -> FORMS.stream()
            .map(form -> "skyweave_compat:" + material + "_" + form)).toList();
    private static final String MARKER = "{\"schema\":1,\"content\":\"" + CONTENT + "\"}\n";
    private CatwalkSaveIdentity() {}

    /** Called while native save access is locked, before level/chunk startup. Existing bytes are never rewritten. */
    public static void prepare(Path world, boolean active) throws IOException {
        var file = world.resolve(FILE);
        if (Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(file) || Files.size(file) > 4096)
                throw new IOException("Catwalk bridge identity is not a bounded regular file: " + file);
            try {
                var value = ConfigJson.object(Files.readString(file));
                if (value.size() != 2 || !value.has("schema") || !value.get("schema").isJsonPrimitive()
                        || !value.get("schema").getAsJsonPrimitive().isNumber() || !value.get("schema").getAsString().equals("1")
                        || !value.has("content") || !value.get("content").isJsonPrimitive()
                        || !value.get("content").getAsJsonPrimitive().isString() || !CONTENT.equals(value.get("content").getAsString()))
                    throw new IllegalArgumentException("Unknown content identity");
            } catch (RuntimeException failure) { throw new IOException("Cannot read catwalk bridge identity; preserve the save and restore its matching Compat version: " + file, failure); }
            if (!active) throw new IOException("This save requires dndecor.deco_catwalks with Create Deco, Design n' Decor, Create, and their required dependencies. Restore the recorded content cohort and startup choice; no blocks or items were converted.");
            return;
        }
        if (active) {
            Files.createDirectories(world);
            Files.writeString(file, MARKER, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        }
    }
}
