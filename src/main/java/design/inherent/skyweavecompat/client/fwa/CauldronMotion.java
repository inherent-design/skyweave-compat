package design.inherent.skyweavecompat.client.fwa;

/** Converts FWA's already-eased native progress into a displacement of resolved surface geometry. */
public final class CauldronMotion {
    private CauldronMotion() {}
    public static double offset(double before, double after, double geometryHeight, double easedProgress) {
        return before + (after - before) * easedProgress - geometryHeight;
    }
}
