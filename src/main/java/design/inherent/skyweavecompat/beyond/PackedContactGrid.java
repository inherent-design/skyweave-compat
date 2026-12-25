package design.inherent.skyweavecompat.beyond;

/** Pinned Minecraft 26/12/26 packing; native monotone axis loops visit a Cartesian grid once. */
public final class PackedContactGrid {
    private PackedContactGrid() {}
    public static boolean unique(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int stride) {
        return stride > 0 && safeEnd(maxX, stride) && safeEnd(maxY, stride) && safeEnd(maxZ, stride)
                && axis(minX, maxX, 1L << 26) && axis(minY, maxY, 1L << 12) && axis(minZ, maxZ, 1L << 26);
    }
    private static boolean safeEnd(int max, int stride) { return (long)max + stride <= Integer.MAX_VALUE; }
    private static boolean axis(int min, int max, long period) {
        long cells = (long)max - min + 1;
        return cells > 0 && cells <= period;
    }
}
