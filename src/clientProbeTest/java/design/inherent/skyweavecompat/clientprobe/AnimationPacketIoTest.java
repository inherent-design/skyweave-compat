/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.FileAlreadyExistsException;
import java.security.MessageDigest;
import java.util.Comparator;
import java.util.HexFormat;

/** Filesystem and wire-contract tests only; this main never initializes Minecraft. */
public final class AnimationPacketIoTest {
    private static int checks, failures;
    private record Fixture(Path root, Path session, Path request, JsonObject value, String planText) {}
    @FunctionalInterface private interface Checked { void run() throws Exception; }

    public static void main(String[] args) throws Exception {
        Path temporary = Files.createTempDirectory("animation-packet-io-").toRealPath();
        try {
            require(AnimationPacketIO.read(temporary, null) == null, "non-packet caller remains unselected");
            Fixture valid = fixture(temporary, "valid");
            require(valid.value.equals(AnimationPacketIO.read(valid.root, valid.request.toString())), "valid exact request");

            Fixture cohort = fixture(temporary, "current-cohort"); var staged = new JsonObject();
            for (int n = 0; n < 625; n++) staged.addProperty("mods/native-dependency-" + n + "-1.21.1-neoforge.jar", "a".repeat(64));
            cohort.value.add("stagedFiles", staged); save(cohort);
            require(Files.size(cohort.request) > 65536 && Files.size(cohort.request) < 131072, "realistic full-cohort request is between plan and request limits");
            require(cohort.value.equals(AnimationPacketIO.read(cohort.root, cohort.request.toString())), "625-file cohort admitted without dropping input hashes");

            Fixture outside = fixture(temporary, "outside");
            rejects(IllegalStateException.class, () -> AnimationPacketIO.read(valid.root, outside.request.toString()), "request outside owned root");
            Path renamed = valid.session.resolve("other.json"); Files.copy(valid.request, renamed);
            rejects(IllegalStateException.class, () -> AnimationPacketIO.read(valid.root, renamed.toString()), "wrong request filename");

            Fixture nonce = fixture(temporary, "nonce"); nonce.value.addProperty("sessionId", "not-a-native-session"); save(nonce);
            rejects(IllegalStateException.class, () -> AnimationPacketIO.read(nonce.root, nonce.request.toString()), "session identity malformed");
            Fixture directory = fixture(temporary, "directory"); directory.value.addProperty("sessionDirectory", valid.session.toString()); save(directory);
            rejects(IllegalStateException.class, () -> AnimationPacketIO.read(directory.root, directory.request.toString()), "session directory mismatch");

            Fixture digest = fixture(temporary, "digest"); Files.writeString(digest.root.resolve("packet-plan.json"), digest.planText + " ");
            rejects(IllegalStateException.class, () -> AnimationPacketIO.read(digest.root, digest.request.toString()), "exact plan bytes changed");
            Fixture embedded = fixture(temporary, "embedded"); embedded.value.getAsJsonObject("plan").addProperty("extra", true); save(embedded);
            rejects(IllegalStateException.class, () -> AnimationPacketIO.read(embedded.root, embedded.request.toString()), "embedded plan changed");
            Fixture hugeRequest = fixture(temporary, "huge-request"); hugeRequest.value.addProperty("padding", "x".repeat(131072)); save(hugeRequest);
            rejects(IllegalStateException.class, () -> AnimationPacketIO.read(hugeRequest.root, hugeRequest.request.toString()), "request byte limit");

            Fixture embeddedHugePlan = fixture(temporary, "embedded-huge-plan"); var largePlan = embeddedHugePlan.value.getAsJsonObject("plan");
            largePlan.addProperty("padding", "x".repeat(65536)); String largePlanText = largePlan.toString();
            Files.writeString(embeddedHugePlan.root.resolve("packet-plan.json"), largePlanText);
            embeddedHugePlan.value.addProperty("planSha256", sha256(largePlanText.getBytes(java.nio.charset.StandardCharsets.UTF_8))); save(embeddedHugePlan);
            require(Files.size(embeddedHugePlan.request) < 131072, "oversized plan fits request envelope for isolating the plan limit");
            rejects(IllegalStateException.class, () -> AnimationPacketIO.read(embeddedHugePlan.root, embeddedHugePlan.request.toString()), "plan retains its independent 64KiB limit");

            Fixture linkedPlan = fixture(temporary, "linked-plan"); Path externalPlan = temporary.resolve("external-plan.json");
            Files.writeString(externalPlan, linkedPlan.planText); Files.delete(linkedPlan.root.resolve("packet-plan.json"));
            Files.createSymbolicLink(linkedPlan.root.resolve("packet-plan.json"), externalPlan);
            rejects(IllegalStateException.class, () -> AnimationPacketIO.read(linkedPlan.root, linkedPlan.request.toString()), "plan must not be a symlink");
            Fixture hugePlan = fixture(temporary, "huge-plan"); String padded = hugePlan.planText + " ".repeat(65536);
            Files.writeString(hugePlan.root.resolve("packet-plan.json"), padded);
            hugePlan.value.addProperty("planSha256", sha256(padded.getBytes(java.nio.charset.StandardCharsets.UTF_8))); save(hugePlan);
            rejects(IllegalStateException.class, () -> AnimationPacketIO.read(hugePlan.root, hugePlan.request.toString()), "even digest-matching whitespace cannot exceed plan byte limit");

            Fixture rootTarget = fixture(temporary, "root-target");
            Path linkedRoot = temporary.resolve("root-link"); Files.createSymbolicLink(linkedRoot, rootTarget.root);
            rootTarget.value.addProperty("sessionDirectory", linkedRoot.resolve("packet-sessions/0001").toString()); save(rootTarget);
            rejects(IllegalStateException.class, () -> AnimationPacketIO.read(linkedRoot, linkedRoot.resolve("packet-sessions/0001/request.json").toString()), "root must not be a symlink");
            Fixture ancestor = fixture(temporary, "ancestor"); Path moved = ancestor.root.resolve("saved-sessions");
            Files.move(ancestor.root.resolve("packet-sessions"), moved); Files.createSymbolicLink(ancestor.root.resolve("packet-sessions"), moved);
            rejects(IllegalStateException.class, () -> AnimationPacketIO.read(ancestor.root, ancestor.request.toString()), "request ancestor must not be a symlink");

            var error = new IllegalStateException("original observer setup failure");
            var rows = AnimationPacketIO.startupFailureCases(valid.value, error);
            require(rows.size() == 3, "all planned cases accounted");
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.get(i).getAsJsonObject();
                require(row.get("ordinal").getAsInt() == i && row.get("id").equals(valid.value.getAsJsonObject("plan").getAsJsonArray("cases").get(i).getAsJsonObject().get("id")), "repeated IDs preserve ordinal " + i);
                require(!row.get("actionStarted").getAsBoolean() && row.get("status").getAsString().equals(i == 0 ? "blocked" : "not_run"), "unstarted state " + i);
                require(!row.has("baseline") && !row.has("reset") && !row.has("checks"), "unknown measurements not fabricated " + i);
            }
            require(rows.get(0).getAsJsonObject().get("error").getAsString().equals(error.toString()), "original error retained");
            AnimationPacketIO.write(valid.root, valid.session, valid.value, rows, error);
            Path resultPath = valid.session.resolve("native-result.json"); byte[] original = Files.readAllBytes(resultPath);
            var result = JsonParser.parseString(new String(original, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            require(result.get("schemaVersion").getAsInt() == 1 && result.get("sessionId").equals(valid.value.get("sessionId"))
                    && result.get("planSha256").equals(valid.value.get("planSha256")) && result.get("pid").getAsLong() == ProcessHandle.current().pid(), "schema/session/plan/direct PID bound");
            require(result.get("cases").equals(rows) && result.get("failure").getAsString().equals(error.toString()), "producer publishes actual rows/error");
            rejects(FileAlreadyExistsException.class, () -> AnimationPacketIO.write(valid.root, valid.session, valid.value, rows, error), "native result never overwritten");
            require(java.util.Arrays.equals(original, Files.readAllBytes(resultPath)), "prior result stays byte identical");

            Fixture changed = fixture(temporary, "changed-before-write"); var admitted = AnimationPacketIO.read(changed.root, changed.request.toString());
            changed.value.addProperty("extra", true); save(changed);
            rejects(IllegalStateException.class, () -> AnimationPacketIO.write(changed.root, changed.session, admitted, rows, error), "request revalidated at publication");
            require(!Files.exists(changed.session.resolve("native-result.json")), "changed request creates no result");
            Fixture changedPlan = fixture(temporary, "plan-changed-before-write");
            var admittedPlan = AnimationPacketIO.read(changedPlan.root, changedPlan.request.toString());
            Files.writeString(changedPlan.root.resolve("packet-plan.json"), changedPlan.planText + " ");
            rejects(IllegalStateException.class, () -> AnimationPacketIO.write(changedPlan.root, changedPlan.session, admittedPlan, rows, error), "plan revalidated at publication");
            require(!Files.exists(changedPlan.session.resolve("native-result.json")), "changed plan creates no result");
            rejects(IllegalStateException.class, () -> AnimationPacketIO.write(valid.root, outside.session, valid.value, rows, error), "different output directory refused");

            var empty = new JsonObject(); var emptyPlan = new JsonObject(); emptyPlan.add("cases", new JsonArray()); empty.add("plan", emptyPlan);
            rejects(IllegalStateException.class, () -> AnimationPacketIO.startupFailureCases(empty, error), "empty error case list refused");
            var tooMany = new JsonArray(); for (int i = 0; i < 65; i++) tooMany.add(new JsonObject()); emptyPlan.add("cases", tooMany);
            rejects(IllegalStateException.class, () -> AnimationPacketIO.startupFailureCases(empty, error), "unbounded error case list refused");
        } finally {
            try (var paths = Files.walk(temporary)) {
                for (var path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
        System.out.println("Animation packet IO: " + checks + " checks, " + failures + " failures; no Minecraft initialized");
        if (failures != 0) throw new AssertionError("Animation packet IO contract failed");
    }

    private static Fixture fixture(Path temporary, String name) throws Exception {
        Path root = temporary.resolve(name); Path session = root.resolve("packet-sessions/0001"); Files.createDirectories(session);
        var plan = new JsonObject(); var cases = new JsonArray();
        for (String id : new String[]{"A", "B", "A"}) { var row = new JsonObject(); row.addProperty("id", id); cases.add(row); }
        plan.add("cases", cases); String text = new GsonBuilder().setPrettyPrinting().create().toJson(plan);
        Files.writeString(root.resolve("packet-plan.json"), text);
        var request = new JsonObject(); request.addProperty("schemaVersion", 1); request.addProperty("sessionId", "0123456789abcdef0123456789abcdef");
        request.addProperty("sessionDirectory", session.toString()); request.addProperty("planSha256", sha256(text.getBytes(java.nio.charset.StandardCharsets.UTF_8))); request.add("plan", plan);
        var fixture = new Fixture(root, session, session.resolve("request.json"), request, text); save(fixture); return fixture;
    }
    private static void save(Fixture fixture) throws Exception { Files.writeString(fixture.request, fixture.value.toString()); }
    private static String sha256(byte[] value) throws Exception { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value)); }
    private static void require(boolean value, String name) { checks++; if (!value) { failures++; System.err.println("FAIL: " + name); } }
    private static void rejects(Class<? extends Exception> expected, Checked action, String name) throws Exception {
        try { action.run(); require(false, name + " was accepted"); }
        catch (Exception error) { require(expected.isInstance(error), name + " unexpected " + error.getClass().getSimpleName()); }
    }
}
