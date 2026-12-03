/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client.fwa;

import java.util.Optional;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

/** Crops a native rectangular particle without stretching its texture or replacing its renderer. */
public final class RippleClip {
    private RippleClip() {}
    public record Bounds(double minX, double maxX, double minZ, double maxZ) {
        public boolean valid() {
            return Double.isFinite(minX) && Double.isFinite(maxX) && Double.isFinite(minZ)
                    && Double.isFinite(maxZ) && minX < maxX && minZ < maxZ;
        }
    }
    public record Corner(float xOffset, float yOffset, float u, float v) {}

    public static Optional<Corner> crop(Bounds bounds, Quaternionfc rotation, double centerX, double centerZ,
            float size, float xOffset, float yOffset, float u, float v,
            float u0, float u1, float v0, float v1) {
        if (bounds == null || !bounds.valid() || rotation == null || !Double.isFinite(centerX)
                || !Double.isFinite(centerZ) || !Float.isFinite(size) || size <= 0
                || Math.abs(xOffset) != 1 || Math.abs(yOffset) != 1
                || !Float.isFinite(u0) || !Float.isFinite(u1) || !Float.isFinite(v0) || !Float.isFinite(v1)
                || u0 == u1 || v0 == v1 || (u != u0 && u != u1) || (v != v0 && v != v1)) return Optional.empty();
        var a = new Vector3f(1, 0, 0).rotate(rotation);
        var b = new Vector3f(0, 1, 0).rotate(rotation);
        // Clamping four original corners is exact only for a horizontal, axis-aligned rectangle.
        // A rotated polygon needs additional vertices, so leave that unqualified shape native.
        if (!axis(a) || !axis(b) || Math.abs(a.dot(b)) > 1e-5) return Optional.empty();
        var nativeOffset = new Vector3f(xOffset, yOffset, 0).rotate(rotation).mul(size);
        double x = centerX + nativeOffset.x, z = centerZ + nativeOffset.z;
        double clippedX = Math.clamp(x, bounds.minX, bounds.maxX);
        double clippedZ = Math.clamp(z, bounds.minZ, bounds.maxZ);
        if (clippedX == x && clippedZ == z) return Optional.of(new Corner(xOffset, yOffset, u, v));
        float cx = (float) (((clippedX - centerX) * a.x + (clippedZ - centerZ) * a.z) / size);
        float cy = (float) (((clippedX - centerX) * b.x + (clippedZ - centerZ) * b.z) / size);
        if (!Float.isFinite(cx) || !Float.isFinite(cy)) return Optional.empty();
        // Derive each face's signed mapping from the actual native corner and sprite endpoints.
        // This preserves the opposite winding's UV orientation as well as an asymmetric crop.
        float du = (u - (u == u0 ? u1 : u0)) / (2 * xOffset);
        float dv = (v - (v == v0 ? v1 : v0)) / (2 * yOffset);
        // A fully separated rectangle collapses to an edge/point, producing no fragments.
        // Keep its otherwise unused UV inside the native sprite rather than sampling its neighbor.
        float clippedU = Math.clamp(u + (cx - xOffset) * du, Math.min(u0, u1), Math.max(u0, u1));
        float clippedV = Math.clamp(v + (cy - yOffset) * dv, Math.min(v0, v1), Math.max(v0, v1));
        return Optional.of(new Corner(cx, cy, clippedU, clippedV));
    }

    private static boolean axis(Vector3f v) {
        return v.isFinite() && Math.abs(v.lengthSquared() - 1) <= 1e-5 && Math.abs(v.y) <= 1e-5
                && (Math.abs(Math.abs(v.x) - 1) <= 1e-5 && Math.abs(v.z) <= 1e-5
                    || Math.abs(Math.abs(v.z) - 1) <= 1e-5 && Math.abs(v.x) <= 1e-5);
    }
}
