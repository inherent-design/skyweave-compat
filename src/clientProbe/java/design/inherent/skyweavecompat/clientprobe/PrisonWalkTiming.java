/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Probe only. Includes the cost of observer input, screenshots and waits. */
final class PrisonWalkTiming {
    private final Samples frames = new Samples(65536);
    private final Samples ticks = new Samples(5000);
    private volatile boolean active;
    private long tickStart;
    private long lastFrame;
    private long arrival;
    private long firstCompiled = -1;

    void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre event) -> tickStart = active ? System.nanoTime() : 0);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            if (active && tickStart != 0) ticks.add(System.nanoTime() - tickStart);
        });
    }

    void start() {
        arrival = System.nanoTime();
        active = true;
    }

    void frame(Minecraft client, BlockPos feet) {
        if (!active) return;
        long now = System.nanoTime();
        if (lastFrame != 0) frames.add(now - lastFrame);
        lastFrame = now;
        if (firstCompiled < 0 && client.level != null && client.levelRenderer.isSectionCompiled(feet))
            firstCompiled = now - arrival;
    }

    void finish(JsonObject report) {
        if (!active) return;
        active = false;
        var result = new JsonObject();
        result.addProperty("arrivalToCompiledObservationNs", firstCompiled);
        result.add("frameIntervalNs", frames.snapshot());
        result.add("serverTickEventSpanNs", ticks.snapshot());
        report.add("walkTiming", result);
    }

    private static final class Samples {
        private final long[] values;
        private int count;
        private int dropped;

        Samples(int capacity) { values = new long[capacity]; }

        synchronized void add(long value) {
            if (count < values.length) values[count++] = value;
            else dropped++;
        }

        synchronized JsonObject snapshot() {
            Arrays.sort(values, 0, count);
            var row = new JsonObject();
            row.addProperty("count", count);
            row.addProperty("dropped", dropped);
            if (count > 0) {
                row.addProperty("median", values[(count - 1) / 2]);
                row.addProperty("p95", values[(count * 95 - 1) / 100]);
                row.addProperty("max", values[count - 1]);
            }
            return row;
        }
    }
}
