package design.inherent.skyweavecompat.rendering;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;

/** Render-thread queue: whole answers are refreshed each frame; deferred requests get first turn next frame. */
public final class CoverageRequests {
    public record Band(int first, int last) {}

    /** All coordinates, including Y, are section indices. A matching request remains
     * conservative as either end moves anywhere inside its cells. */
    public record Bounds(int cameraX, int cameraZ, int minimumX, int minimumZ, int maximumX, int maximumZ,
                         int cameraY, int minimumY, int maximumY) {
        public Band band(CoverageFootprint.Cell cell) {
            // In the horizontal max norm, distance along any camera-to-build
            // segment is proportional to the fraction travelled. Each endpoint
            // can move through an entire cell, hence the one-cell margins here.
            int offset = Math.max(Math.abs(cell.x() - cameraX), Math.abs(cell.z() - cameraZ));
            int nearX = Math.max(minimumX - cameraX, cameraX - maximumX);
            int nearZ = Math.max(minimumZ - cameraZ, cameraZ - maximumZ);
            int near = Math.max(0, Math.max(nearX, nearZ) - 1);
            int farX = Math.max(maximumX - cameraX, cameraX - minimumX);
            int farZ = Math.max(maximumZ - cameraZ, cameraZ - minimumZ);
            int far = Math.max(farX, farZ) + 1;
            int earliest = Math.min(far, Math.max(0, offset - 1));
            int latest = Math.min(near, offset + 1);
            // Fold the lower and upper endpoint sections through the entire
            // feasible interval. Round outwards, then keep one section of padding.
            int low = shift(minimumY - cameraY, earliest, far, latest, near);
            int high = -shift(cameraY - maximumY, earliest, far, latest, near);
            return new Band(cameraY + low - 1, cameraY + high + 1);
        }

        private static int shift(int delta, int earliest, int far, int latest, int near) {
            if (delta >= 0) return (int) Math.floorDiv((long) delta * earliest, far);
            return near == 0 ? delta : (int) Math.floorDiv((long) delta * latest, near);
        }
    }
    @FunctionalInterface public interface Probe { CoverageColumns.State read(CoverageFootprint.Cell cell, Bounds bounds); }
    private static final class Entry {
        final Bounds bounds;
        final CoverageFootprint footprint;
        long frame = -1;
        boolean ready;
        Entry(Bounds bounds, int maximumCells) {
            this.bounds = bounds;
            footprint = CoverageFootprint.create((double) bounds.cameraX * 16, (double) bounds.cameraZ * 16,
                    (double) bounds.minimumX * 16, (double) bounds.minimumZ * 16,
                    (double) bounds.maximumX * 16 + 15, (double) bounds.maximumZ * 16 + 15, maximumCells);
        }
    }
    private final int maximumEntries, maximumCells, frameBudget;
    private final Map<Object, Entry> entries = new LinkedHashMap<>(16, .75f, true);
    private final LinkedHashSet<Object> pending = new LinkedHashSet<>();
    private Object context;
    private long frame = -1, prepared = -1;
    private int remaining, reads;

    public CoverageRequests(int maximumEntries, int maximumCells, int frameBudget) {
        if (maximumEntries < 1 || maximumEntries > 1024 || maximumCells < 1 || maximumCells > 16384
                || frameBudget < maximumCells || frameBudget > 65536) throw new IllegalArgumentException("Invalid coverage budgets");
        this.maximumEntries = maximumEntries; this.maximumCells = maximumCells; this.frameBudget = frameBudget;
    }

    public void begin(long frame, Object context) {
        if (this.context != context) { clear(); this.context = context; }
        if (this.frame != frame) { this.frame = frame; remaining = frameBudget; reads = 0; prepared = -1; }
    }

    public boolean ready(Object id, Bounds bounds, Probe probe) {
        if (context == null || frame < 0 || bounds.minimumY > bounds.maximumY) return false;
        if (prepared != frame) {
            prepared = frame;
            // Copy only the bounded ID queue: get() changes LRU order, and evaluation rotates pending entries.
            for (Object key : new ArrayList<>(pending)) {
                var entry = entries.get(key);
                if (entry != null) evaluate(key, entry, probe);
            }
        }
        var entry = entries.get(id);
        if (entry == null || !entry.bounds.equals(bounds)) {
            entry = new Entry(bounds, maximumCells); entries.put(id, entry); pending.add(id);
            while (entries.size() > maximumEntries) {
                Object eldest = entries.keySet().iterator().next(); entries.remove(eldest); pending.remove(eldest);
            }
        }
        evaluate(id, entry, probe);
        return entry.frame == frame && entry.ready;
    }

    private void evaluate(Object id, Entry entry, Probe probe) {
        if (entry.frame == frame) return;
        if (entry.footprint.status() != CoverageFootprint.Status.VALID) {
            entry.frame = frame; entry.ready = false; pending.remove(id); return;
        }
        if (entry.footprint.cells().size() > remaining) { pending.remove(id); pending.addFirst(id); return; }
        pending.remove(id);
        entry.ready = true;
        for (var cell : entry.footprint.cells()) {
            remaining--; reads++;
            if (probe.read(cell, entry.bounds) == CoverageColumns.State.UNKNOWN) { entry.ready = false; break; }
        }
        entry.frame = frame;
        pending.add(id);
    }

    public void clear() { entries.clear(); pending.clear(); context = null; frame = prepared = -1; remaining = reads = 0; }
    public int reads() { return reads; }
    public int size() { return entries.size(); }
}
