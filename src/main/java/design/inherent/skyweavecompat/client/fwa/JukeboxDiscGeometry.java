package design.inherent.skyweavecompat.client.fwa;

/** The rotation envelope of a unit disc quad, independently of Minecraft's render APIs. */
public final class JukeboxDiscGeometry {
    private JukeboxDiscGeometry() {}

    public record Horizontal(double minX, double minZ, double maxX, double maxZ) {}

    public static Horizontal sweep(boolean spinning, double pivotX, double pivotZ) {
        if (!Double.isFinite(pivotX) || !Double.isFinite(pivotZ)) return null;
        if (!spinning) return new Horizontal(0, 0, 1, 1);
        double x = Math.max(Math.abs(pivotX), Math.abs(1 - pivotX));
        double z = Math.max(Math.abs(pivotZ), Math.abs(1 - pivotZ));
        double radius = Math.hypot(x, z);
        if (!Double.isFinite(radius + Math.abs(pivotX) + Math.abs(pivotZ))) return null;
        return new Horizontal(pivotX - radius, pivotZ - radius, pivotX + radius, pivotZ + radius);
    }
}
