/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Dedicated spatial fixture only. Keep primitive samples, never chunks or futures. */
public final class PrisonSpatialCosts {
    private static final int LIMIT = 4096;
    private static final long origin = System.nanoTime();
    private static final ArrayList<Sample> samples = new ArrayList<>();
    private static final JsonArray bodies = new JsonArray();
    private static boolean overflow;

    private PrisonSpatialCosts() {}

    public static final class Sample {
        private final String phase;
        private final int x, z;
        private final long start;
        private volatile long nanos = -1;
        private boolean failed;

        private Sample(String phase, int x, int z) {
            this.phase = phase;
            this.x = x;
            this.z = z;
            start = System.nanoTime() - origin;
        }

        public void finish(boolean success) {
            failed = !success;
            nanos = System.nanoTime() - origin - start;
        }

        public void follow(CompletableFuture<?> result) {
            result.whenComplete((value, error) -> finish(error == null && value != null));
        }

        private JsonObject json() {
            long duration = nanos;
            var row = new JsonObject();
            row.addProperty("phase", phase);
            row.addProperty("x", x);
            row.addProperty("z", z);
            row.addProperty("startNs", start);
            if (duration >= 0) {
                row.addProperty("durationNs", duration);
                row.addProperty("failed", failed);
            }
            return row;
        }
    }

    public static synchronized Sample begin(String phase, int x, int z) {
        var sample = new Sample(phase, x, z);
        if (samples.size() < LIMIT) samples.add(sample);
        else overflow = true;
        return sample;
    }

    // The survey already requests these exact chunks, in this order.
    // Keep call latency separate from the much longer whole-body comparison.
    static ChunkAccess request(ServerLevel world, ChunkPos position, ChunkStatus status) {
        var source = world.getChunkSource();
        var sample = begin(status == ChunkStatus.NOISE ? "requestNoise" : "requestFull", position.x, position.z);
        ChunkAccess result = null;
        try {
            result = source.getChunk(position.x, position.z, status, true);
            return result;
        } finally {
            sample.finish(result != null);
        }
    }

    static void body(ChunkAccess chunk, int nonAir, int entityStates) {
        var row = new JsonObject();
        row.addProperty("x", chunk.getPos().x);
        row.addProperty("z", chunk.getPos().z);
        row.addProperty("lightCorrect", chunk.isLightCorrect());
        row.addProperty("nonAir", nonAir);
        row.addProperty("entityStates", entityStates);
        bodies.add(row);
    }

    static synchronized JsonObject snapshot() {
        var data = new JsonObject();
        var rows = new JsonArray();
        for (var sample : samples) rows.add(sample.json());
        data.addProperty("windowNs", System.nanoTime() - origin);
        data.addProperty("overflow", overflow);
        data.add("samples", rows);
        data.add("bodies", bodies);
        return data;
    }
}
