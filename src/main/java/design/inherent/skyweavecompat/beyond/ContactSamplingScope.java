package design.inherent.skyweavecompat.beyond;

/** Synchronous native invocation only; no world, body, position, or fluid survives the call. */
public final class ContactSamplingScope implements AutoCloseable {
    private static final ThreadLocal<ContactSamplingScope> CURRENT = new ThreadLocal<>();
    private final ContactSamplingScope previous;
    private final boolean sampling, bounds;
    private final int lower, upperExclusive;
    private boolean unique, thinX, thinZ;
    private int firstY, lastY;

    private ContactSamplingScope(boolean sampling, boolean bounds, int lower, int upperExclusive) {
        this.sampling = sampling; this.bounds = bounds; this.lower = lower; this.upperExclusive = upperExclusive;
        previous = CURRENT.get();
        CURRENT.set(this);
    }
    public static ContactSamplingScope open() { return open(true, false, 0, 0); }
    public static ContactSamplingScope open(boolean sampling, boolean bounds, int lower, int upperExclusive) {
        return new ContactSamplingScope(sampling, bounds, lower, upperExclusive);
    }
    public static void prepare(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int stride) {
        var scope = CURRENT.get();
        if (scope == null) throw new IllegalStateException("No native contact sampling invocation");
        scope.unique = PackedContactGrid.unique(minX, minY, minZ, maxX, maxY, maxZ, stride);
        scope.firstY = minY; scope.lastY = maxY;
        // Aliased native packed keys can suppress later points. Preserve that fallback unchanged.
        if (scope.bounds && scope.unique) {
            var window = NativeSampleWindow.intersect(minY, maxY, scope.sampling ? 1 : stride, scope.lower, scope.upperExclusive);
            scope.firstY = window.first(); scope.lastY = window.last();
        }
        scope.thinX = scope.sampling && (long)maxX - minX + 1 == 3;
        scope.thinZ = scope.sampling && (long)maxZ - minZ + 1 == 3;
    }
    public static int firstY() { return CURRENT.get().firstY; }
    public static int lastY() { return CURRENT.get().lastY; }
    public static boolean sampling() { var scope = CURRENT.get(); return scope != null && scope.sampling; }
    public static boolean unique() { var scope = CURRENT.get(); return scope != null && scope.sampling && scope.unique; }
    public static boolean thinX() { var scope = CURRENT.get(); return scope != null && scope.thinX; }
    public static boolean thinZ() { var scope = CURRENT.get(); return scope != null && scope.thinZ; }
    @Override public void close() {
        if (CURRENT.get() != this) throw new IllegalStateException("Native contact sampling invocation closed out of order");
        if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
    }
}
