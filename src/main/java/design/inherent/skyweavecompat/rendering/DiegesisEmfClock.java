package design.inherent.skyweavecompat.rendering;

/** Preserve Diegesis's elapsed-time test and native timestamp writer after its first scan. */
public final class DiegesisEmfClock {
    private DiegesisEmfClock() {}

    public static long checkedAt(long original, long now) {
        // Subtraction in the native guard then yields 5001, including across long wrap.
        return original == Long.MIN_VALUE ? now - 5001L : original;
    }
}
