package design.inherent.skyweavecompat.beyond;

/** Intersect a native regular grid plus its final endpoint without adding clipped endpoints. */
public record NativeSampleWindow(int first, int last) {
    public static NativeSampleWindow intersect(int start, int end, int stride, int lower, int upperExclusive) {
        if (stride <= 0 || start > end || lower >= upperExclusive)
            throw new IllegalArgumentException("Invalid native sample interval");
        long lo = Math.max((long)start, lower), hi = Math.min((long)end, (long)upperExclusive - 1);
        if (lo > hi) return new NativeSampleWindow(1, 0);
        long first = start + Math.ceilDiv(lo - start, stride) * stride;
        long last = start + Math.floorDiv(hi - start, stride) * stride;
        // The original nextSample also visits end when the regular grid is unaligned.
        if (end <= hi) last = end;
        if (first > hi) return end <= hi ? new NativeSampleWindow(end, end) : new NativeSampleWindow(1, 0);
        return new NativeSampleWindow((int)first, (int)last);
    }
}
