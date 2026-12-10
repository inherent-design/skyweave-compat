/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;

/** One temporary native runtime option in a marked owned bench; never save or reload preferences. */
final class TouchStretchControl {
    private static final String KEY = "buttonpress.stretch";
    private final Class<?> api;
    private final Field nativeFile;
    private final Object instance;
    private final Path file;
    private final String fileDigest;
    private final JsonObject original;
    private final JsonArray events;
    private boolean changeAttempted;

    TouchStretchControl(Path root, JsonArray events) throws Exception {
        this.events = events;
        api = Class.forName("strm.emfcompat.core.EMFCompatConfig");
        nativeFile = api.getDeclaredField("file"); nativeFile.setAccessible(true);
        Path owned = root.toAbsolutePath().normalize();
        file = ((File) nativeFile.get(null)).toPath().toAbsolutePath().normalize();
        if (!file.equals(owned.resolve("config/emf_compat.json")))
            throw new IllegalStateException("Native Touch config is outside the owned bench");
        for (Path path = file; !path.equals(owned); path = path.getParent())
            if (Files.isSymbolicLink(path)) throw new IllegalStateException("Symlink in native Touch config path");
        if (Files.isSymbolicLink(owned) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
            throw new IllegalStateException("Native Touch config is not a regular owned file");
        fileDigest = digest(); instance = currentInstance(); original = snapshot();
        if (!effective()) throw new IllegalStateException("Native stretch control requires an originally enabled option");
        verify(); record("initial", "unchanged");
    }

    boolean effective() throws Exception {
        return (Boolean) api.getMethod("getBoolean", String.class, boolean.class).invoke(null, KEY, true);
    }

    void request(boolean enabled, String phase) throws Exception {
        verify();
        if (enabled) { restore(phase); return; }
        boolean needsChange = snapshot().equals(original);
        if (needsChange) {
            // A failed invocation might already have changed the map: cleanup reads its actual state.
            changeAttempted = true;
            api.getMethod("setBoolean", String.class, boolean.class).invoke(null, KEY, false);
        }
        verify();
        if (effective()) throw new IllegalStateException("Native stretch OFF did not reach the native getter");
        record(phase, needsChange ? "runtime_off" : "already_off");
    }

    void restore(String phase) throws Exception {
        verify();
        boolean wasOriginal = snapshot().equals(original);
        if (!wasOriginal) {
            var booleans = original.getAsJsonObject("booleans");
            if (booleans.has(KEY)) {
                api.getMethod("setBoolean", String.class, boolean.class).invoke(null, KEY, booleans.get(KEY).getAsBoolean());
            } else {
                // The provider exposes this map publicly; remove only our exact temporary false entry.
                var current = (Map<?, ?>) api.getField("booleans").get(instance);
                if (!current.remove(KEY, Boolean.FALSE))
                    throw new IllegalStateException("Temporary native stretch entry changed; restoration refused");
            }
        }
        if (!snapshot().equals(original) || !effective() || !digest().equals(fileDigest))
            throw new IllegalStateException("Native stretch restoration did not reproduce the original preferences");
        changeAttempted = false; record(phase, wasOriginal ? "already_original" : "original_restored");
    }

    private void verify() throws Exception {
        Path configured = ((File) nativeFile.get(null)).toPath().toAbsolutePath().normalize();
        if (!configured.equals(file) || currentInstance() != instance || !digest().equals(fileDigest))
            throw new IllegalStateException("Native config identity or file changed; option write refused");
        var current = snapshot();
        if (current.equals(original)) return;
        var expected = original.deepCopy(); expected.getAsJsonObject("booleans").addProperty(KEY, false);
        if (!changeAttempted || !current.equals(expected))
            throw new IllegalStateException("Unrelated native preferences changed; option write refused");
    }

    private Object currentInstance() throws Exception {
        var value = api.getMethod("get").invoke(null);
        if (value == null) throw new IllegalStateException("Native Touch config is unavailable");
        return value;
    }

    private JsonObject snapshot() throws Exception {
        return new Gson().toJsonTree(currentInstance()).getAsJsonObject();
    }

    private String digest() throws Exception {
        if (Files.isSymbolicLink(file.getParent()) || Files.isSymbolicLink(file.getParent().getParent())
                || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 131072)
            throw new IllegalStateException("Native Touch config exceeds the bounded regular-file contract");
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
    }

    private void record(String phase, String action) throws Exception {
        if (events.size() >= 32) throw new IllegalStateException("Native stretch control event bound exceeded");
        var row = new JsonObject(); row.addProperty("phase", phase); row.addProperty("action", action);
        row.addProperty("option", KEY); row.addProperty("effective", effective());
        var values = snapshot().getAsJsonObject("booleans"); row.addProperty("rawPresent", values.has(KEY));
        if (values.has(KEY)) row.add("rawValue", values.get(KEY));
        row.addProperty("originalRawPresent", original.getAsJsonObject("booleans").has(KEY));
        row.addProperty("originalConfigurationRestored", snapshot().equals(original));
        row.addProperty("nativeFileUnchanged", digest().equals(fileDigest));
        row.addProperty("nativeFile", file.toString()); row.addProperty("nativeFileSHA256", fileDigest);
        events.add(row);
    }
}
