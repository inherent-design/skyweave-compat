/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.LinkedHashMap;
import java.util.List;

/** Passive follow-up of just the worker samples selected at one contact deadline.
 * No back reference to the watch, workers, futures or terrain. */
final class PrisonTaskRelease {
    private final long sampled = System.nanoTime();
    private final JsonObject report = new JsonObject();
    private final JsonArray calls = new JsonArray();
    private final LinkedHashMap<Integer, JsonObject> tasks = new LinkedHashMap<>();
    private PrisonPreviewRelease runner;
    private boolean sealed;

    // Called under the same window lock that selects the sample and records exits.
    PrisonTaskRelease(JsonObject sample, long origin, long opened) {
        report.addProperty("openedNanos", opened - origin);
        report.addProperty("sampleNanos", sampled - origin);
        report.add("serverTick", sample.get("serverTick"));
        report.add("calls", calls);
        for (String role : List.of("running", "secondRunning", "pending")) {
            if (!sample.has(role)) continue;
            var source = sample.getAsJsonObject(role);
            var task = new JsonObject();
            task.addProperty("role", role);
            task.add("id", source.get("id"));
            for (String kind : List.of("placement", "plan", "fit")) {
                if (source.has(kind)) task.add(kind, source.getAsJsonObject(kind).get("number"));
            }
            task.add("events", new JsonArray());
            calls.add(task);
            tasks.put(source.get("id").getAsInt(), task);
        }
    }

    // No additional stack or nested-operation samples. Keep the same bound
    // as the gap report and expose any omitted calls via the stage counters.
    boolean include(int id, String stage, int x, int z, boolean pending) {
        if (!tasks.containsKey(id)) {
            var task = new JsonObject();
            task.addProperty("role", pending ? "otherPending" : "otherRunning");
            task.addProperty("id", id);
            task.addProperty("stage", stage);
            task.addProperty("x", x);
            task.addProperty("z", z);
            task.add("events", new JsonArray());
            calls.add(task);
            tasks.put(id, task);
        }
        return tasks.size() < 16;
    }

    private JsonObject append(JsonObject task, String kind) {
        var event = new JsonObject();
        event.addProperty("kind", kind);
        event.addProperty("nanos", System.nanoTime() - sampled);
        task.getAsJsonArray("events").add(event);
        return event;
    }

    synchronized void ended(int id, String kind, int number, boolean normal, JsonObject usage, JsonObject sinks) {
        var task = tasks.get(id);
        // Further fits or placements in the same task belong to a different observation.
        if (sealed || task == null || !task.has(kind) || task.get(kind).getAsInt() != number) return;
        var event = append(task, kind);
        event.addProperty("normal", normal);
        if (usage != null) event.add("cavities", usage);
        if (sinks != null) event.add("sinks", sinks);
    }

    synchronized void boundary(int id, String kind, Throwable error) {
        var task = tasks.get(id);
        if (sealed || task == null) return;
        var event = append(task, kind);
        if (error != null) event.addProperty("type", error.getClass().getName());
    }

    void preview(int submission, int x, int z, PrisonPreviewRelease runner) {
        this.runner = runner;
        var last = new JsonObject();
        last.addProperty("submission", submission);
        last.addProperty("x", x);
        last.addProperty("z", z);
        report.add("lastPreview", last);
    }

    synchronized JsonObject atStop() {
        if (runner != null) report.getAsJsonObject("lastPreview").add("run", runner.describe(sampled));
        sealed = true;
        report.addProperty("elapsedNanos", System.nanoTime() - sampled);
        return report;
    }
}
