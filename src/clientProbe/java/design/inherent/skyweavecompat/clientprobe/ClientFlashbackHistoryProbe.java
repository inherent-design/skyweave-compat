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
        check(root.getFileName().toString().startsWith("skyweave-history-")
                && Files.isRegularFile(root.resolve("flashback-history-fixture.json")), "Owned history fixture required");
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
            check(version("flashback").equals("0.39.10") && Set.of("1.0.19", "1.0.21").contains(bridge), "Exact reviewed history providers required");
            report.addProperty("core", version("flashback"));report.addProperty("bridge", bridge);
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
            report.addProperty("historyFailures", failures);report.addProperty("probeCompleted", true);
            report.addProperty("scope", "Actual registered native codec observations; no UI gestures, scene undo, disk reopen, recording, seek or replay acceptance");
        } catch (Throwable failure) {
            unwrap(failure).printStackTrace();report.addProperty("probeCompleted", false);report.addProperty("contextError", unwrap(failure).toString());
        } finally {
            try { Files.writeString(root.resolve("flashback-history-proof.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report)); }
            catch (Exception failure) { throw new IllegalStateException(failure); }
            mc.stop();
        }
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
