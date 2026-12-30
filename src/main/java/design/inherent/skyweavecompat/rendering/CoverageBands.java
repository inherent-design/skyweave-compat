package design.inherent.skyweavecompat.rendering;

/**
 * A negative test for mesh handover. Eight by eight groups of rendered columns,
 * with 16-block vertical bands measured from the dimension floor. A match never
 * asserts exact geometry, air, or gameplay support.
 */
public final class CoverageBands {
    /** Present only on the inspected renderer. Older storage adapters do not observe vertical slices. */
    public interface Receiver {}

    public static final int CELLS = 64;
    private final long[] masks;
    private final long incomplete;

    public CoverageBands(long[] masks, long incomplete) {
        if (masks.length != CELLS) throw new IllegalArgumentException("Expected 64 coverage cells");
        this.masks = masks.clone();
        this.incomplete = incomplete;
    }

    public static int cell(int x, int z) { return (x >> 3) * 8 + (z >> 3); }

    public static long mask(int bottom, int top) {
        if (top <= bottom || bottom < 0 || top > 1024) return 0;
        return (-1L << (bottom >> 4)) & (-1L >>> (63 - ((top - 1) >> 4)));
    }

    /** Compare the parent's relevant 4x4 quadrant against the 8x8 child.
     * Completed input may legitimately have changed, even to empty air.
     * A pending upload can still be drawing its previous version.
     */
    boolean missing(CoverageBands parent, int qx, int qz, boolean replacing) {
        if (!replacing && incomplete == 0) return false;
        for (int x = 0; x < 4; x++) for (int z = 0; z < 4; z++) {
            int i = x * 16 + z * 2;
            if (!replacing && (incomplete & (0x303L << i)) == 0) continue;
            long need = parent.masks[(qx * 4 + x) * 8 + qz * 4 + z];
            if (need == 0) continue;
            long seen = masks[i] | masks[i+1] | masks[i+8] | masks[i+9];
            if ((need & ~seen) != 0) return true;
        }
        return false;
    }
}
