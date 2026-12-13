/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.HexFormat;

/** Native adapter transport only: no Minecraft initialization, actions, or reset assertions. */
final class AnimationPacketIO {
    private static final int PLAN_BYTES = 65536;
    // A full verified cohort manifest is larger than its plan; both retain explicit independent bounds.
    private static final int REQUEST_BYTES = 131072;

    static JsonObject read(Path root, String selected) throws Exception {
        if (selected == null) return null;
        Path actualRoot = root.toAbsolutePath().normalize();
        Path request = checkedRequest(actualRoot, Path.of(selected));
        var value = JsonParser.parseString(new String(readBounded(request, REQUEST_BYTES), StandardCharsets.UTF_8)).getAsJsonObject();
        if (value.get("schemaVersion").getAsInt() != 1 || !value.get("sessionId").getAsString().matches("[a-f0-9]{32}")
                || !Path.of(value.get("sessionDirectory").getAsString()).toAbsolutePath().normalize().equals(request.getParent()))
            throw new IllegalStateException("Packet request identity mismatch");
        Path planFile = actualRoot.resolve("packet-plan.json");
        if (!Files.isRegularFile(planFile, LinkOption.NOFOLLOW_LINKS) || Files.size(planFile) > PLAN_BYTES)
            throw new IllegalStateException("Invalid bounded animation packet plan");
        byte[] plan = readBounded(planFile, PLAN_BYTES);
        String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(plan));
        if (!digest.equals(value.get("planSha256").getAsString())
                || !JsonParser.parseString(new String(plan, StandardCharsets.UTF_8)).equals(value.get("plan")))
            throw new IllegalStateException("Packet plan changed after host admission");
        return value;
    }

    private static byte[] readBounded(Path file, int limit) throws java.io.IOException {
        try (var channel = Files.newByteChannel(file, java.util.Set.of(StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS));
                var stream = java.nio.channels.Channels.newInputStream(channel)) {
            byte[] bytes = stream.readNBytes(limit + 1);
            if (bytes.length > limit) throw new IllegalStateException("Animation packet input grew beyond its byte limit");
            return bytes;
        }
    }

    private static Path checkedRequest(Path root, Path selected) throws Exception {
        Path request = selected.toAbsolutePath().normalize();
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)
                || !request.startsWith(root.resolve("packet-sessions")) || !request.getFileName().toString().equals("request.json")
                || !Files.isRegularFile(request, LinkOption.NOFOLLOW_LINKS))
            throw new IllegalStateException("Invalid animation host request path");
        if (Files.size(request) > REQUEST_BYTES) throw new IllegalStateException("Animation host request exceeds its 128KiB manifest limit");
        for (Path next = request; !next.equals(root); next = next.getParent())
            if (Files.isSymbolicLink(next)) throw new IllegalStateException("Symlink in packet request");
        return request;
    }

    static JsonArray startupFailureCases(JsonObject request, Throwable error) {
        var planned = request.getAsJsonObject("plan").getAsJsonArray("cases");
        if (planned.isEmpty() || planned.size() > 64) throw new IllegalStateException("Unbounded startup failure case list");
        var rows = new JsonArray();
        for (int ordinal = 0; ordinal < planned.size(); ordinal++) {
            var row = new JsonObject(); row.addProperty("ordinal", ordinal);
            row.add("id", planned.get(ordinal).getAsJsonObject().get("id"));
            row.addProperty("status", ordinal == 0 ? "blocked" : "not_run");
            row.addProperty("actionStarted", false);
            if (ordinal == 0) {
                row.addProperty("error", error.toString());
                row.addProperty("preflightFailure", error.toString());
            }
            rows.add(row);
        }
        return rows;
    }

    static void write(Path root, Path output, JsonObject request, JsonArray cases, Throwable error) throws Exception {
        Path directory = output.toAbsolutePath().normalize();
        if (!directory.equals(Path.of(request.get("sessionDirectory").getAsString()).toAbsolutePath().normalize()))
            throw new IllegalStateException("Native packet output differs from the admitted session");
        // Revalidate before writing, including ancestor links and the still-bound plan.
        if (!request.equals(read(root, directory.resolve("request.json").toString())))
            throw new IllegalStateException("Packet request changed before native result publication");
        var result = new JsonObject(); result.addProperty("schemaVersion", 1);
        result.add("sessionId", request.get("sessionId")); result.add("planSha256", request.get("planSha256"));
        result.addProperty("pid", ProcessHandle.current().pid()); result.add("cases", cases);
        if (error != null) result.addProperty("failure", error.toString());
        Files.writeString(directory.resolve("native-result.json"), new GsonBuilder().setPrettyPrinting().create().toJson(result), StandardOpenOption.CREATE_NEW);
    }

    private AnimationPacketIO() {}
}
