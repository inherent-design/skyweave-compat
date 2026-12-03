/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client.fwa;

import java.util.Optional;
import net.minecraft.core.Direction;
import org.joml.Matrix4fc;

/** The actual rectangular top face of an admitted native cauldron fluid model. */
public record CauldronSurface(double y, RippleClip.Bounds bounds) {
    private static final double EPS = 1e-6;

    public static Optional<CauldronSurface> from(CauldronSnapshot snapshot) {
        CauldronSurface result = null;
        for (var layer : snapshot.layers()) for (var entry : layer.surface()) {
            var quad = entry.nativeQuad();
            if (quad.getDirection() != Direction.UP) continue;
            int[] data = quad.getVertices();
            if (data.length != 32) return Optional.empty();
            double y = Float.intBitsToFloat(data[1]);
            double minX = Double.POSITIVE_INFINITY, maxX = Double.NEGATIVE_INFINITY;
            double minZ = Double.POSITIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
            for (int i = 0; i < 4; i++) {
                float x = Float.intBitsToFloat(data[i * 8]), z = Float.intBitsToFloat(data[i * 8 + 2]);
                float vertexY = Float.intBitsToFloat(data[i * 8 + 1]);
                if (!Float.isFinite(x) || !Float.isFinite(z) || !Double.isFinite(y)
                        || !Float.isFinite(vertexY) || Math.abs(vertexY - y) > EPS) return Optional.empty();
                minX = Math.min(minX, x); maxX = Math.max(maxX, x);
                minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
            }
            var bounds = new RippleClip.Bounds(minX, maxX, minZ, maxZ);
            if (!bounds.valid()) return Optional.empty();
            int corners = 0;
            for (int i = 0; i < 4; i++) {
                double x = Float.intBitsToFloat(data[i * 8]), z = Float.intBitsToFloat(data[i * 8 + 2]);
                int xi = near(x, minX) ? 0 : near(x, maxX) ? 1 : -1;
                int zi = near(z, minZ) ? 0 : near(z, maxZ) ? 1 : -1;
                if (xi < 0 || zi < 0) return Optional.empty();
                corners |= 1 << (xi + 2 * zi);
            }
            if (corners != 15) return Optional.empty();
            var candidate = new CauldronSurface(y, bounds);
            // Multiple material layers may cover the same plane. Disjoint/irregular surfaces
            // require polygon clipping and must not be silently replaced by their bounding box.
            if (result != null && !same(result, candidate)) return Optional.empty();
            result = candidate;
        }
        return Optional.ofNullable(result);
    }

    public CauldronSurface translated(double x, double y, double z) {
        return new CauldronSurface(this.y + y, new RippleClip.Bounds(bounds.minX() + x,
                bounds.maxX() + x, bounds.minZ() + z, bounds.maxZ() + z));
    }

    /** Ordinary native translation only; other frames retain their original particle renderer. */
    public Optional<CauldronSurface> presented(Matrix4fc pose, double cameraX, double cameraY, double cameraZ,
            double surfaceOffset) {
        if (!pose.isFinite() || !Double.isFinite(cameraX) || !Double.isFinite(cameraY)
                || !Double.isFinite(cameraZ) || !Double.isFinite(surfaceOffset)
                || !near(pose.m00(), 1) || !near(pose.m11(), 1) || !near(pose.m22(), 1) || !near(pose.m33(), 1)
                || !near(pose.m01(), 0) || !near(pose.m02(), 0) || !near(pose.m03(), 0)
                || !near(pose.m10(), 0) || !near(pose.m12(), 0) || !near(pose.m13(), 0)
                || !near(pose.m20(), 0) || !near(pose.m21(), 0) || !near(pose.m23(), 0)) return Optional.empty();
        return Optional.of(translated(pose.m30() + cameraX, pose.m31() + cameraY + surfaceOffset,
                pose.m32() + cameraZ));
    }

    private static boolean same(CauldronSurface a, CauldronSurface b) {
        return near(a.y, b.y) && near(a.bounds.minX(), b.bounds.minX()) && near(a.bounds.maxX(), b.bounds.maxX())
                && near(a.bounds.minZ(), b.bounds.minZ()) && near(a.bounds.maxZ(), b.bounds.maxZ());
    }
    private static boolean near(double a, double b) { return Double.isFinite(a) && Double.isFinite(b) && Math.abs(a - b) <= EPS; }
}
