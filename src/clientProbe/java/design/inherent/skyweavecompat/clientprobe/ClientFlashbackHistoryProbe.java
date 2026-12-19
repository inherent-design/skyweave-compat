/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3d;

/** Runs the original registered history codecs after actual Flashback client initialization. */
final class ClientFlashbackHistoryProbe {
    private final Path root = FMLPaths.GAMEDIR.get().toAbsolutePath().normalize();
    private boolean done;

    ClientFlashbackHistoryProbe() {
        boolean namedFixture = root.getFileName().toString().startsWith("skyweave-history-")
                || root.getFileName().toString().equals(".minecraft")
                    && root.getParent().getFileName().toString().startsWith("skyweave-history-");
        var admission = root.resolve("flashback-history-fixture.json");
        check(!Files.isSymbolicLink(admission) && Files.isRegularFile(admission), "Owned history fixture required");
        try {
            check(Files.size(admission) <= 4096, "Bounded history admission required");
            var marker = JsonParser.parseString(Files.readString(admission)).getAsJsonObject();
            String selected = System.getProperty("skyweave_compat.probe.selectedGameDirectory", "");
            boolean selectedClient = !selected.isEmpty() && root.equals(Path.of(java.net.URI.create(selected)).toAbsolutePath().normalize())
                    && marker.has("selectedGameDirectory") && selected.equals(marker.get("selectedGameDirectory").getAsString())
                    && marker.has("session") && marker.get("session").getAsString().equals(
                        System.getProperty("skyweave_compat.probe.ownedSession", ""));
            check(namedFixture || selectedClient, "Named fixture or separately selected exact client required");
        } catch (java.io.IOException failure) {
            throw new IllegalStateException("History fixture admission", failure);
        }
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (done || mc.getOverlay() != null || !(mc.screen instanceof TitleScreen)) return;
        done = true;var report = new JsonObject();var rows = new JsonArray();report.add("subjects", rows);
        try {
            var marker = JsonParser.parseString(Files.readString(root.resolve("flashback-history-fixture.json"))).getAsJsonObject();
            check(marker.get("owner").getAsString().equals("portfolio8-native-history"), "Wrong history fixture owner");
            String bridge = version("flashback_neoforge_fixed");
            check(version("flashback").equals("0.39.10") && Set.of("1.0.19", "1.0.21", "1.0.24", "1.0.26").contains(bridge), "Exact reviewed history providers required");
            report.addProperty("core", version("flashback"));report.addProperty("bridge", bridge);
            boolean historyHook = design.inherent.skyweavecompat.OptionalIntegrations.enabled(
                    design.inherent.skyweavecompat.Feature.FLASHBACK_KEYFRAME_HISTORY);
            report.addProperty("compatHistoryHook", historyHook);
            if (bridge.equals("1.0.26")) {
                check(!historyHook, "Upstream126 must own its history fix without a duplicate Compat hook");
                var nativeAdapter = Class.forName("com.moulberry.flashback.keyframe.Keyframe$TypeAdapter");
                check(Arrays.stream(nativeAdapter.getDeclaredMethods()).noneMatch(method ->
                        method.getName().contains("nativeHistoryCodec")), "Retired history injection must be absent");
                report.addProperty("retiredHistoryInjectionAbsent", true);
            }
            // Use the exact global factory used by native EditorState.save/load; no substitute adapters.
            var gson = (Gson) Class.forName("com.moulberry.flashback.FlashbackGson").getField("COMPRESSED").get(null);
            var base = Class.forName("com.moulberry.flashback.keyframe.Keyframe");
            var type = Class.forName("com.moulberry.flashback.keyframe.KeyframeType");
            var history = Class.forName("com.moulberry.flashback.state.EditorSceneHistoryAction");
            var set = Class.forName("com.moulberry.flashback.state.EditorSceneHistoryAction$SetKeyframe");
            var setAdapter = Class.forName("com.moulberry.flashback.state.EditorSceneHistoryAction$SetKeyframe$TypeAdapter");
            report.addProperty("forcedBaseRedirectPresent", Arrays.stream(setAdapter.getDeclaredMethods())
                    .anyMatch(method -> method.getName().contains("serializeHistoryKeyframeAsBaseType")));
            var actionConstructor = set.getConstructor(type, int.class, int.class, base);
            var interpolation = Class.forName("com.moulberry.flashback.keyframe.interpolation.InterpolationType");
            var part = Class.forName("com.moulberry.flashback.combo_options.TrackingBodyPart");
            var entity = Class.forName("com.moulberry.flashback.keyframe.impl.TrackEntityKeyframe").getConstructor(
                    UUID.class, part, float.class, float.class, Vector3d.class, Vector3d.class, float.class, interpolation)
                    .newInstance(new UUID(17, 23), enumValue(part, "BODY"), 13f, -7f,
                            new Vector3d(1, 2, 3), new Vector3d(4, 5, 6), 9f, enumValue(interpolation, "LINEAR"));
            Object[] subjects = {
                Class.forName("com.moulberry.flashback.keyframe.impl.FOVKeyframe").getConstructor(float.class).newInstance(74.5f),
                entity,
                Class.forName("com.moulberry.flashback.keyframe.impl.TimelapseKeyframe").getConstructor(int.class).newInstance(137)
            };
            int failures = 0;
            for (Object subject : subjects) {
                var row = new JsonObject();rows.add(row);row.addProperty("class", subject.getClass().getName());
                // Failure here is a context/setup error, not the history defect being investigated.
                var concrete = gson.toJsonTree(subject, subject.getClass());row.add("nativeConcrete", concrete);
                Object action = actionConstructor.newInstance(base.getMethod("keyframeType").invoke(subject), 0, 37, subject);
                try {
                    var encoded = gson.toJsonTree(action, history);row.add("nativeHistory", encoded);
                    Object decoded = gson.fromJson(encoded, history);check(set.isInstance(decoded), "Native history action type changed");
                    check((int) set.getMethod("trackIndex").invoke(decoded) == 0 && (int) set.getMethod("tick").invoke(decoded) == 37,
                            "Native history coordinates changed");
                    Object copy = set.getMethod("keyframe").invoke(decoded);check(copy.getClass() == subject.getClass(), "Native keyframe class changed");
                    var restored = gson.toJsonTree(copy, copy.getClass());row.add("restoredConcrete", restored);
                    check(concrete.equals(restored), "Native history changed keyframe values");row.addProperty("historyRoundtrip", true);
                } catch (Throwable failure) {
                    failures++;var cause = unwrap(failure);row.addProperty("historyRoundtrip", false);
                    row.addProperty("failureClass", cause.getClass().getName());row.addProperty("failure", String.valueOf(cause.getMessage()));
                }
            }
            if (marker.has("diskMode")) {
                var disk = diskRoundtrip(gson, base, type, subjects, marker.get("diskMode").getAsString(), marker);
                report.add("disk", disk);
                check(disk.get("passed").getAsBoolean(), "Native history disk roundtrip failed: " + disk);
            }
            report.addProperty("historyFailures", failures);report.addProperty("probeCompleted", true);
            report.addProperty("scope", marker.has("diskMode")
                    ? "Original EditorState save/load and native scene undo/redo in owned state; no UI gestures, recordings, seek or replay acceptance"
                    : "Actual registered native codec observations; no UI gestures, scene undo, disk reopen, recording, seek or replay acceptance");
        } catch (Throwable failure) {
            unwrap(failure).printStackTrace();report.addProperty("probeCompleted", false);report.addProperty("contextError", unwrap(failure).toString());
        } finally {
            if (Boolean.getBoolean("skyweave_compat.probe.nativeProfile")) {
                try { report.add("profile", ClientFixtureProfile.capture()); }
                catch (Throwable failure) { report.addProperty("probeCompleted", false);report.addProperty("profileError", failure.toString()); }
            }
            try { Files.writeString(root.resolve("flashback-history-proof.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report)); }
            catch (Exception failure) { throw new IllegalStateException(failure); }
            mc.stop();
        }
    }

    @SuppressWarnings("unchecked")
    private JsonObject diskRoundtrip(Gson gson, Class<?> base, Class<?> type, Object[] subjects, String mode, JsonObject marker) {
        var result = new JsonObject();result.addProperty("mode", mode);String stage = "construct";
        try {
            check(Set.of("write", "read").contains(mode), "Unknown disk fixture mode");
            var stateClass = Class.forName("com.moulberry.flashback.state.EditorState");
            var sceneClass = Class.forName("com.moulberry.flashback.state.EditorScene");
            var trackClass = Class.forName("com.moulberry.flashback.state.KeyframeTrack");
            var file = root.resolve("native-history-state.json");
            check(!Files.isSymbolicLink(file), "No linked editor fixture");
            Object state;
            if (mode.equals("write")) {
                check(!Files.exists(file), "Writer requires new owned state file");
                state = stateClass.getConstructor().newInstance();
                long lock = (long) stateClass.getMethod("acquireWrite").invoke(state);
                try {
                    var scenes = (List<Object>) stateClass.getMethod("getScenes", long.class).invoke(state, lock);
                    Object scene = sceneClass.getConstructor(String.class).newInstance("Native history migration");
                    scenes.add(scene);stateClass.getMethod("setSceneIndex", int.class, long.class).invoke(state, scenes.size() - 1, lock);
                    var tracks = (List<Object>) sceneClass.getField("keyframeTracks").get(scene);
                    for (int i = 0; i < subjects.length; i++) {
                        Object keyframeType = base.getMethod("keyframeType").invoke(subjects[i]);
                        tracks.add(trackClass.getConstructor(type).newInstance(keyframeType));
                        sceneClass.getMethod("setKeyframe", int.class, int.class, base).invoke(scene, i, 37 + i, subjects[i]);
                    }
                } finally { stateClass.getMethod("release", long.class).invoke(state, lock); }
                stage = "save";stateClass.getMethod("markDirty").invoke(state);
                stateClass.getMethod("save", Path.class).invoke(state, file);
            } else {
                check(Files.isRegularFile(file) && marker.has("diskSHA"), "Reader requires closed owned state");
                check(digest(file).equals(marker.get("diskSHA").getAsString()), "Closed writer state changed");
            }
            check(Files.isRegularFile(file) && Files.size(file) <= 2 * 1024 * 1024, "Bounded native saved state required");
            result.addProperty("savedSHA", digest(file));
            stage = "load";state = stateClass.getMethod("load", Path.class).invoke(null, file);
            check(stateClass.isInstance(state), "Native state load returned no state");
            var snapshots = new JsonArray();result.add("snapshots", snapshots);
            snapshots.add(checkState(gson, state, subjects, subjects.length));
            var messages = new ArrayList<String>();java.util.function.Consumer<String> notices = messages::add;
            stage = "undo";
            for (int i = subjects.length - 1; i >= 0; i--) {
                editHistory(state, "undo", notices);snapshots.add(checkState(gson, state, subjects, i));
            }
            stage = "redo";
            for (int i = 1; i <= subjects.length; i++) {
                editHistory(state, "redo", notices);snapshots.add(checkState(gson, state, subjects, i));
            }
            check(messages.size() == 6 && messages.stream().noneMatch(Objects::isNull), "Six native undo/redo notices required");
            result.add("nativeNotices", new Gson().toJsonTree(messages));
            stage = "resave";var redone = root.resolve("native-history-state-redone.json");
            check(!Files.exists(redone), "No existing resave fixture");stateClass.getMethod("save", Path.class).invoke(state, redone);
            check(JsonParser.parseString(Files.readString(file)).equals(JsonParser.parseString(Files.readString(redone))),
                    "Native undo/redo changed persisted state");
            result.addProperty("redoneSHA", digest(redone));result.addProperty("passed", true);
        } catch (Throwable failure) {
            var cause = unwrap(failure);result.addProperty("passed", false);result.addProperty("stage", stage);
            result.addProperty("failureClass", cause.getClass().getName());result.addProperty("failure", String.valueOf(cause.getMessage()));
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static JsonArray checkState(Gson gson, Object state, Object[] subjects, int populatedTracks) throws Exception {
        Class<?> stateClass = state.getClass();long lock = (long) stateClass.getMethod("acquireRead").invoke(state);
        try {
            Object scene = stateClass.getMethod("getCurrentScene", long.class).invoke(state, lock);
            check(scene.getClass().getField("name").get(scene).equals("Native history migration"), "Focused scene changed");
            var tracks = (List<Object>) scene.getClass().getField("keyframeTracks").get(scene);
            check(tracks.size() == subjects.length, "Native track count changed");var rows = new JsonArray();
            for (int i = 0; i < tracks.size(); i++) {
                Object track = tracks.get(i);var frames = (Map<Integer, Object>) track.getClass().getField("keyframesByTick").get(track);
                var row = new JsonObject();row.addProperty("track", i);row.addProperty("tick", 37 + i);
                check(frames.size() == (i < populatedTracks ? 1 : 0), "Native history changed unexpected track");
                if (i < populatedTracks) {
                    Object copy = frames.get(37 + i);check(copy != null && copy.getClass() == subjects[i].getClass(), "Keyframe type or tick changed");
                    var concrete = gson.toJsonTree(copy, copy.getClass());
                    check(concrete.equals(gson.toJsonTree(subjects[i], subjects[i].getClass())), "Native stored keyframe values changed");
                    row.add("keyframe", concrete);
                }
                rows.add(row);
            }
            return rows;
        } finally { stateClass.getMethod("release", long.class).invoke(state, lock); }
    }

    private static void editHistory(Object state, String operation, java.util.function.Consumer<String> notices) throws Exception {
        Class<?> stateClass = state.getClass();long lock = (long) stateClass.getMethod("acquireWrite").invoke(state);
        try {
            Object scene = stateClass.getMethod("getCurrentScene", long.class).invoke(state, lock);
            scene.getClass().getMethod(operation, java.util.function.Consumer.class).invoke(scene, notices);
        } finally { stateClass.getMethod("release", long.class).invoke(state, lock); }
    }

    private static String digest(Path file) throws Exception {
        check(Files.size(file) <= 2 * 1024 * 1024, "Bounded editor state required");
        return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
    }
    private static String version(String id) { return ModList.get().getModContainerById(id).orElseThrow().getModInfo().getVersion().toString(); }
    private static Object enumValue(Class<?> type, String name) {
        return Arrays.stream(type.getEnumConstants()).filter(value -> ((Enum<?>) value).name().equals(name)).findFirst().orElseThrow();
    }
    private static Throwable unwrap(Throwable failure) {
        while (failure instanceof InvocationTargetException wrapper && wrapper.getCause() != null) failure = wrapper.getCause();return failure;
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
