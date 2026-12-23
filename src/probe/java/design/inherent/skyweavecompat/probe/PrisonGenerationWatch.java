/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.probe.mixin.spatial.JourneyChunkView;


import design.inherent.skyweavecompat.terrain.structure.StructureFamily;
import design.inherent.skyweavecompat.terrain.structure.StructureSelection.Owner;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.StructureSet;

/** Optional, bounded observations of existing terrain work during setup or contact. */
public final class PrisonGenerationWatch implements AutoCloseable {
    private static volatile PrisonGenerationWatch active;
    private final ServerLevel world;
    private final ChunkPos center;
    private final int radius;
    private final Window window = new Window();
    // Submissions and interval changes are both on the server thread.
    private int submissions;
    private int previewX, previewZ;
    private PrisonPreviewRelease preview;
    private JsonObject replacedPreview;
    private JsonArray snapshots = new JsonArray();
    private final JsonObject extent = new JsonObject();

    PrisonGenerationWatch(ServerLevel world, ChunkPos center, int margin, JsonObject evidence) {
        this.world = world;
        this.center = center;
        var pyramid = ChunkPyramid.GENERATION_PYRAMID;
        var starts = ChunkStatus.STRUCTURE_STARTS;
        int direct = pyramid.getStepTo(ChunkStatus.STRUCTURE_REFERENCES).directDependencies().getRadiusOf(starts);
        int full = pyramid.getStepTo(ChunkStatus.FULL).getAccumulatedRadiusOf(starts);
        radius = full + margin;
        if (active != null || direct < 1 || full < direct || margin < 1 || radius > 16)
            throw new IllegalStateException("Unexpected generation watch extent");
        extent.addProperty("runningLimit", 2);
        extent.addProperty("referenceRadius", direct);
        extent.addProperty("fullRadius", full);
        extent.addProperty("radius", radius);
        interval(evidence);
        active = this;
    }

    // Preserve task identities across a deliberate second contact. A new
    // array leaves the original deadline and snapshots unchanged.
    void interval(JsonObject evidence) {
        window.opened = System.nanoTime();
        submissions = 0;
        preview = null;
        replacedPreview = null;
        var data = extent.deepCopy();
        snapshots = new JsonArray();
        data.add("snapshots", snapshots);
        evidence.add("generation", data);
    }

    public static void submitted(int x, int z, PrisonPreviewRelease runner) {
        var watch = active;
        if (watch == null || !watch.world.getServer().isSameThread()) return;
        // Consuming a miss can submit the next prediction in the same tick.
        // Copy the provider's final batch before replacing this reference.
        if (watch.preview != null && watch.window.tracePlacements)
            watch.replacedPreview = watch.previewCounts();
        watch.submissions++;
        watch.previewX = x;
        watch.previewZ = z;
        watch.preview = runner;
    }

    private boolean contains(ServerLevel level, ChunkPos pos) {
        return world == level && Math.abs(center.x - pos.x) <= radius && Math.abs(center.z - pos.z) <= radius;
    }

    // Record the registry key only. Never retain the provider, pass, entry or
    // action, and never hold the observation lock while placement runs.
    public static Object placement(ChunkPos pos, StructureSet.StructureSelectionEntry entry, Supplier<?> action) {
        var watch = active;
        if (watch == null) return action.get();
        var key = entry.structure().unwrapKey();
        if (key.isEmpty()) return action.get();
        var attempt = watch.window.enter(pos, key.get().location().toString());
        if (attempt == null) return action.get();
        boolean normal = false;
        try {
            var result = action.get();
            normal = true;
            return result;
        } finally {
            watch.window.leave(attempt, System.nanoTime() - attempt.began(), normal);
        }
    }

    public static <T> T planning(Owner owner, StructureFamily family, boolean fit, Supplier<T> action) {
        var watch = active;
        if (watch == null) return action.get();
        var window = watch.window;
        var work = window.startPlan(owner, family, fit);
        if (work == null) return action.get();
        boolean normal = false;
        try {
            T result = action.get();
            normal = true;
            return result;
        } finally {
            window.endPlan(work, fit, normal);
        }
    }

    public static CompletableFuture<ChunkAccess> observe(ServerLevel level, ChunkStatus stage, ChunkPos pos,
            Supplier<CompletableFuture<ChunkAccess>> original) {
        var watch = active;
        if (watch == null || !watch.contains(level, pos)) return original.get();
        var window = watch.window;
        var call = window.begin(stage, pos);
        if (call == null) return original.get();
        CompletableFuture<ChunkAccess> future;
        long invoked = System.nanoTime();
        try {
            future = original.get();
        } catch (RuntimeException | Error thrown) {
            window.finish(call, thrown, true);
            throw thrown;
        }
        if (future == null) {
            window.finish(call, new IllegalStateException("Missing native future"), true);
            return null;
        }
        window.returned(call, System.nanoTime() - invoked);
        // Keep the native result and exception path intact. The callback
        // retains counters only, never the world, chunk, future or player.
        future.whenComplete((chunk, error) -> window.finish(call, error, false));
        return future;
    }

    static char code(JourneyChunkView cache, long key) {
        var holder = cache.skyweave$journeyHolder(key);
        if (holder == null) return '-';
        var status = holder.getLatestStatus();
        if (status == null) return '?';
        if (status.isBefore(ChunkStatus.STRUCTURE_STARTS)) return 'e';
        if (status.isBefore(ChunkStatus.STRUCTURE_REFERENCES)) return 's';
        if (status.isBefore(ChunkStatus.BIOMES)) return 'r';
        if (status.isBefore(ChunkStatus.NOISE)) return 'b';
        if (status.isBefore(ChunkStatus.FULL)) return 'n';
        return 'f';
    }

    void sample(int tick) {
        sample(tick, false);
    }

    PrisonTaskRelease sample(int tick, boolean deadline) {
        var cache = (JourneyChunkView)(Object)world.getChunkSource();
        var cells = new StringBuilder();
        for (int z = -radius; z <= radius; z++) for (int x = -radius; x <= radius; x++)
            cells.append(code(cache, ChunkPos.asLong(center.x + x, center.z + z)));
        var row = new JsonObject();
        row.addProperty("serverTick", tick);
        row.addProperty("cells", cells.toString());
        var release = window.snapshot(row, deadline);
        if (release != null && preview != null) release.preview(submissions, previewX, previewZ, preview);
        snapshots.add(row);
        return release;
    }

    @Override public void close() {
        if (active == this) active = null;
        window.close();
    }

    private record Call(int id, String stage, int x, int z, long began) {}
    // Only the live worker owns this association. Retained deadline reports
    // keep a progress meter and exit state, never the thread or the task.
    private record Provider(PrisonPreviewRelease runner, Thread worker) {}
    private static final AtomicReference<Provider> PROVIDER = new AtomicReference<>();

    static void observing(PrisonPreviewRelease runner, Runnable task) {
        var provider = new Provider(runner, Thread.currentThread());
        boolean attached = PROVIDER.compareAndSet(null, provider);
        try { task.run(); }
        finally {
            if (attached) PROVIDER.compareAndSet(provider, null);
        }
    }

    // Sample outside the runner monitor. The worker may already be serving
    // another submission when we get the stack, even on the same island.
    private void sampleStack(JsonObject result) {
        var current = PROVIDER.get();
        if (current == null || current.runner() != preview) return;
        StackTraceElement[] stack;
        try {
            stack = current.worker().getStackTrace();
        } catch (SecurityException unavailable) {
            return;
        }
        if (PROVIDER.get() != current) return;
        int boundary = -1;
        for (int i = 0; i < stack.length; i++) {
            if (stack[i].getClassName().equals("design.inherent.skyweavecompat.prison.PrisonTerrainProfiles")
                    && stack[i].getMethodName().equals("preview")) {
                if (boundary >= 0) return;
                boundary = i;
            }
        }
        if (boundary < 0) return;
        var details = new JsonObject();
        PrisonGenerationWatch.stack(details, stack, boundary + 1);
        result.add("providerStack", details);
    }

    private JsonObject previewCounts() {
        var work = new JsonObject();
        work.addProperty("submission", submissions);
        work.addProperty("x", previewX);
        work.addProperty("z", previewZ);
        preview.sample(work);
        return work;
    }

    void samplePreview(JsonObject tick) {
        if (preview == null || !window.tracePlacements) return;
        var work = previewCounts();
        if (replacedPreview != null) {
            work.add("previous", replacedPreview);
            replacedPreview = null;
        }
        if (tick.get("ticksLeft").getAsInt() % 10 == 0 && tick.get("previewStage").getAsString().equals("running"))
            sampleStack(work);
        tick.add("previewWork", work);
    }

    // Keep both ends of deep noise stacks, excluding unrelated executor frames.
    private static void stack(JsonObject details, StackTraceElement[] stack, int depth) {
        int top = Math.min(12, depth), tail = Math.max(top, depth - 16);
        details.add("frames", Window.frames(stack, 0, top));
        details.addProperty("omitted", tail - top);
        details.add("callers", Window.frames(stack, tail, depth));
    }





    private record Work(int number, Call call, Owner owner, StructureFamily family, int request, long began,
            String providerTrace) {
        JsonObject describe(String clock, long elapsed) {
            var value = new JsonObject();
            value.addProperty("number", number);
            value.addProperty("task", call.id());
            value.addProperty("cellX", owner.cellX());
            value.addProperty("cellZ", owner.cellZ());
            value.addProperty("family", family.key);
            if (request != 0) value.addProperty("request", request);


            value.addProperty(clock, elapsed);
            return value;
        }
    }

    // Guarded by the containing Window. Each synchronous task can have one
    // outer request and one family in progress. Keep only the longest completion.
    private static final class Timing {
        final LinkedHashMap<Call, Work> active = new LinkedHashMap<>();
        int entered, finished;
        Work longest;
        long nanos;

        JsonObject snapshot() {
            var row = new JsonObject();
            row.addProperty("entered", entered);
            row.addProperty("finished", finished);
            if (longest != null) row.add("longest", longest.describe("nanos", nanos));
            return row;
        }
    }

    private record Attempt(int number, Call call, String structure, long began) {
        JsonObject describe() {
            var value = new JsonObject();
            value.addProperty("number", number);
            value.addProperty("task", call.id());
            value.addProperty("structure", structure);
            value.addProperty("x", call.x());
            value.addProperty("z", call.z());
            return value;
        }
    }
    private static final class Counts {
        int entered, returned, completed, failed, threw;
        Call slowestReturn;
        long returnNanos;

        JsonObject json() {
            var row = new JsonObject();
            row.addProperty("entered", entered);
            row.addProperty("returned", returned);
            row.addProperty("completed", completed);
            row.addProperty("failed", failed);
            row.addProperty("threw", threw);
            return row;
        }
    }

    // A thread value exists only while the native method itself is running.
    // A null value denotes a returned future whose completion is outstanding.
    private static final class Window {
        private final long origin = System.nanoTime();
        private long opened; // Server thread only, same clock for both contacts.
        private final boolean tracePlacements = Boolean.getBoolean("neighbors.probe.prisonJourney.arrivalTrace");
        private final LinkedHashMap<String, Counts> counts = new LinkedHashMap<>();
        private final LinkedHashMap<Call, Thread> calls = new LinkedHashMap<>();
        private final LinkedHashMap<Call, Attempt> attempts = new LinkedHashMap<>();
        private final Timing plans = new Timing(), fits = new Timing();




        private int entered, finished;
        private Attempt longest;
        private long longestNanos;
        private boolean closed, overflow;
        private int next;
        private JsonObject firstFailure;
        private final ArrayList<PrisonTaskRelease> releases = new ArrayList<>(2);

        private Call currentStart() {
            if (closed || !tracePlacements) return null;
            Call owner = null;
            for (var entry : calls.entrySet()) {
                if (entry.getValue() != Thread.currentThread()) continue;
                if (owner != null) return null; // Ambiguous nested worker.
                owner = entry.getKey();
            }
            return owner != null && owner.stage().equals(ChunkStatus.STRUCTURE_STARTS.toString()) ? owner : null;
        }

        synchronized Work startPlan(Owner owner, StructureFamily family, boolean fit) {
            var call = currentStart();
            var timer = fit ? fits : plans;
            if (call == null || timer.active.containsKey(call)) return null;
            var parent = plans.active.get(call);
            if (fit && (parent == null || !parent.owner().equals(owner)
                    || family.ordinal() > parent.family().ordinal())) return null;

            var work = new Work(++timer.entered, call, owner, family, fit ? parent.number() : 0, System.nanoTime(),
                    null);
            timer.active.put(call, work);
            return work;
        }

        synchronized void endPlan(Work work, boolean fit, boolean normal) {
            long duration = System.nanoTime() - work.began();

            if (!releases.isEmpty()) {


                for (var release : releases)
                    release.ended(work.call().id(), fit ? "fit" : "plan", work.number(), normal, null, null);
            }
            if (closed) return;
            var timer = fit ? fits : plans;


            timer.active.remove(work.call());
            timer.finished++;
            if (timer.longest == null || duration > timer.nanos) {
                timer.longest = work;
                timer.nanos = duration;
            }
        }

        synchronized Attempt enter(ChunkPos pos, String structure) {
            var owner = currentStart();
            if (owner == null || owner.x() != pos.x || owner.z() != pos.z || attempts.containsKey(owner)) return null;
            var attempt = new Attempt(++entered, owner, structure, System.nanoTime());
            attempts.put(owner, attempt);
            return attempt;
        }

        synchronized void leave(Attempt attempt, long nanos, boolean normal) {
            for (var release : releases)
                release.ended(attempt.call().id(), "placement", attempt.number(), normal, null, null);
            if (closed) return;
            attempts.remove(attempt.call());
            finished++;
            if (longest == null || nanos > longestNanos) {
                longest = attempt;
                longestNanos = nanos;
            }
        }

        synchronized Call begin(ChunkStatus status, ChunkPos pos) {
            if (closed) return null;
            if (calls.size() >= 4096) {
                overflow = true;
                return null;
            }
            String name = status.toString();
            var call = new Call(++next, name, pos.x, pos.z, System.nanoTime());
            counts.computeIfAbsent(name, ignored -> new Counts()).entered++;
            calls.put(call, Thread.currentThread());
            return call;
        }

        // Only the synchronous interval around the native invocation. A
        // returned future can still be pending when the watch closes.
        synchronized void returned(Call call, long nanos) {
            for (var release : releases) release.boundary(call.id(), "returned", null);
            if (closed) return;
            var stats = counts.get(call.stage());
            stats.returned++;
            if (stats.slowestReturn == null || nanos > stats.returnNanos) {
                stats.slowestReturn = call;
                stats.returnNanos = nanos;
            }
            calls.put(call, null);
        }

        synchronized void finish(Call call, Throwable error, boolean synchronous) {
            for (var release : releases)
                release.boundary(call.id(), synchronous ? "threw" : error == null ? "completed" : "failed", error);
            if (closed) return;
            var stats = counts.get(call.stage());
            calls.remove(call);
            if (synchronous) stats.threw++;
            else if (error == null) stats.completed++;
            else stats.failed++;
            if (error != null && firstFailure == null) {
                firstFailure = describe(call);
                firstFailure.addProperty("synchronous", synchronous);
                firstFailure.addProperty("type", error.getClass().getName());
            }
        }

        private static JsonObject describe(Call call) {
            return describe(call, System.nanoTime());
        }

        private static JsonObject describe(Call call, long now) {
            var value = new JsonObject();
            value.addProperty("id", call.id());
            value.addProperty("stage", call.stage());
            value.addProperty("x", call.x());
            value.addProperty("z", call.z());
            value.addProperty("ageMs", (now - call.began()) / 1_000_000L);
            return value;
        }

        private record Running(Call call, Thread thread, JsonObject details, Attempt attempt, Work plan, Work fit) {}

        PrisonTaskRelease snapshot(JsonObject row, boolean deadline) {
            PrisonTaskRelease release = null;
            var running = new ArrayList<Running>(2);
            synchronized (this) {
                var totals = new JsonObject();
                var slowest = new JsonObject();
                counts.forEach((stage, stats) -> {
                    totals.add(stage, stats.json());
                    if (stats.slowestReturn == null) return;
                    var value = new JsonObject();
                    value.addProperty("id", stats.slowestReturn.id());
                    value.addProperty("x", stats.slowestReturn.x());
                    value.addProperty("z", stats.slowestReturn.z());
                    value.addProperty("nanos", stats.returnNanos);
                    slowest.add(stage, value);
                });
                row.add("tasks", totals);
                row.add("slowestReturn", slowest);
                if (tracePlacements) {
                    var placements = new JsonObject();
                    placements.addProperty("entered", entered);
                    placements.addProperty("finished", finished);
                    if (longest != null) {
                        var sample = longest.describe();
                        sample.addProperty("nanos", longestNanos);
                        placements.add("longest", sample);
                    }
                    row.add("placements", placements);
                    row.add("plans", plans.snapshot());
                    var families = fits.snapshot();
                    families.addProperty("providerCounters", "unavailable on current Main");


                    row.add("fits", families);
                }
                row.addProperty("overflow", overflow);
                if (firstFailure != null) row.add("firstFailure", firstFailure);
                for (var entry : calls.entrySet()) {
                    if (entry.getValue() == null) {
                        if (!row.has("pending")) row.add("pending", describe(entry.getKey()));
                    } else if (running.size() < 2) {
                        long now = System.nanoTime();
                        var details = describe(entry.getKey(), now);
                        row.add(running.isEmpty() ? "running" : "secondRunning", details);
                        var attempt = attempts.get(entry.getKey());
                        if (attempt != null) {
                            var sample = attempt.describe();
                            sample.addProperty("ageMs", (now - attempt.began()) / 1_000_000L);
                            details.add("placement", sample);
                        }
                        var plan = plans.active.get(entry.getKey());
                        var fit = fits.active.get(entry.getKey());
                        if (plan != null) details.add("plan", plan.describe("ageMs", (now-plan.began())/1_000_000L));
                        if (fit != null) details.add("fit", fit.describe("ageMs", (now-fit.began())/1_000_000L));
                        running.add(new Running(entry.getKey(), entry.getValue(), details, attempt, plan, fit));
                    }
                    if (running.size() == 2 && row.has("pending")) break;
                }
                if (deadline) {
                    if (releases.size() >= 2) throw new IllegalStateException("Too many contact deadlines");
                    release = new PrisonTaskRelease(row, origin, opened);
                    for (var entry : calls.entrySet()) {
                        var call = entry.getKey();
                        if (!release.include(call.id(), call.stage(), call.x(), call.z(), entry.getValue() == null))
                            break;
                    }
                    releases.add(release);
                }
            }
            for (var task : running) capture(task);
            return release;
        }

        private void capture(Running task) {
            // Sample outside the monitor. Discard returned, reused or nested
            // workers rather than attributing their stack to the wrong call.
            StackTraceElement[] stack;
            try {
                stack = task.thread().getStackTrace();
            } catch (SecurityException unavailable) {
                return;
            }
            synchronized (this) {
                if (calls.get(task.call()) != task.thread() || attempts.get(task.call()) != task.attempt()
                        || plans.active.get(task.call()) != task.plan() || fits.active.get(task.call()) != task.fit()) return;
            }
            int depth = -1;
            for (int i = 0; i < stack.length; i++) {
                if (stack[i].getClassName().equals(PrisonGenerationWatch.class.getName())
                        && stack[i].getMethodName().equals("observe")) {
                    if (depth >= 0) return;
                    depth = i;
                }
            }
            if (depth < 0) return;
            PrisonGenerationWatch.stack(task.details(), stack, depth);
        }

        private static JsonArray frames(StackTraceElement[] stack, int start, int end) {
            var result = new JsonArray();
            for (int i = start; i < end; i++)
                result.add(stack[i].getClassName() + "." + stack[i].getMethodName());
            return result;
        }

        synchronized void close() {
            closed = true;
            calls.clear();
            attempts.clear();
            plans.active.clear();
            fits.active.clear();
        }
    }
}
