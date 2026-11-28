/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.parachutist;

import org.joml.Vector3dc;

/** Read a published world-space polyline; do not query or mutate the physics handle. */
public final class RopeReach {
    private RopeReach() {}

    public static boolean near(Iterable<? extends Vector3dc> points, double x, double y, double z, double range) {
        if (!finite(x, y, z) || !Double.isFinite(range) || range < 0 || !Double.isFinite(range * range)) return false;
        boolean previous = false, segment = false;
        double ax = 0, ay = 0, az = 0, closest = Double.POSITIVE_INFINITY;
        for (var point : points) {
            double bx = point.x(), by = point.y(), bz = point.z();
            if (!finite(bx, by, bz)) return false;
            if (previous) {
                double dx = bx - ax, dy = by - ay, dz = bz - az;
                double length = dx * dx + dy * dy + dz * dz;
                if (!Double.isFinite(length)) return false;
                // The native hover reader also ignores segments shorter than 1e-6.
                if (length >= 1e-12) {
                    segment = true;
                    double dot = (x - ax) * dx + (y - ay) * dy + (z - az) * dz;
                    if (!Double.isFinite(dot)) return false;
                    double t = Math.clamp(dot / length, 0, 1);
                    double ex = x - (ax + t * dx), ey = y - (ay + t * dy), ez = z - (az + t * dz);
                    double distance = ex * ex + ey * ey + ez * ez;
                    if (!Double.isFinite(distance)) return false;
                    closest = Math.min(closest, distance);
                }
            }
            previous = true; ax = bx; ay = by; az = bz;
        }
        return segment && closest <= range * range;
    }

    private static boolean finite(double x, double y, double z) {
        return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z);
    }
}
