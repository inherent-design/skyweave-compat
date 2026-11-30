package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.client.fwa.JukeboxDiscGeometry;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class JukeboxDiscGeometryTest {
    @Test void nativeSpinningCornersStayInsideFiniteEnvelope() {
        for (double x : new double[] {-.75, 0, .5, 1, 2}) for (double z : new double[] {-.5, .5, 1.5}) {
            var box = JukeboxDiscGeometry.sweep(true, x, z);
            for (int degree = 0; degree < 360; degree++) for (double a : new double[] {0, 1}) for (double b : new double[] {0, 1}) {
                double angle = Math.toRadians(degree), c = Math.cos(angle), s = Math.sin(angle);
                double px = x + c * (a - x) + s * (b - z), pz = z - s * (a - x) + c * (b - z);
                assertTrue(px >= box.minX() - 1e-14 && px <= box.maxX() + 1e-14);
                assertTrue(pz >= box.minZ() - 1e-14 && pz <= box.maxZ() + 1e-14);
            }
        }
    }

    @Test void nativeRestingAndNonfiniteInputsAreSeparate() {
        assertEquals(new JukeboxDiscGeometry.Horizontal(0, 0, 1, 1), JukeboxDiscGeometry.sweep(false, 12, -9));
        assertNull(JukeboxDiscGeometry.sweep(true, Double.NaN, .5));
        assertNull(JukeboxDiscGeometry.sweep(true, .5, Double.POSITIVE_INFINITY));
        var spin = JukeboxDiscGeometry.sweep(true, .5, .5);
        assertTrue(spin.minX() < 0 && spin.maxX() > 1, "The original unit block misses rotated disc corners");
    }
}
