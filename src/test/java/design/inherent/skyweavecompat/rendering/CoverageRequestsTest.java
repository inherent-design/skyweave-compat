package design.inherent.skyweavecompat.rendering;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CoverageRequestsTest {
    private static CoverageRequests.Bounds bounds(int distance) { return new CoverageRequests.Bounds(0, 0, distance, 0, distance, 0, 70, 60, 80); }
    @Test void aLowUnbuiltSectionUnderTheCameraDoesNotHideAHigherApproach() {
        var path = new CoverageRequests.Bounds(-922, -1525, -913, -1525, -913, -1524, 20, 17, 18);
        var eye = path.band(new CoverageFootprint.Cell(-922, -1525));
        assertEquals(new CoverageRequests.Band(18, 21), eye);
        assertTrue(path.band(new CoverageFootprint.Cell(-913, -1524)).first() <= 16);
        var crossing = path.band(new CoverageFootprint.Cell(-917, -1525));
        assertTrue(crossing.first() <= 17 && crossing.last() >= 20);
        var overhead = new CoverageRequests.Bounds(-2, 3, -4, 3, 0, 6, 9, 19, 21);
        assertEquals(new CoverageRequests.Band(8, 22), overhead.band(new CoverageFootprint.Cell(-2, 3)));
    }

    @Test void everySampledSightlineIncludesBothNeighborSections() {
        var random = new java.util.Random(0x51ab1e);
        for (int k = 0; k < 1024; k++) {
            int cx = random.nextInt(-96, 96), cz = random.nextInt(-96, 96), cy = random.nextInt(-8, 48);
            int x = cx + random.nextInt(-48, 48), z = cz + random.nextInt(-48, 48), y = random.nextInt(-8, 48);
            int w = random.nextInt(7), d = random.nextInt(7), h = random.nextInt(7);
            var request = new CoverageRequests.Bounds(cx, cz, x, z, x + w, z + d, cy, y, y + h);
            for (int corner = 0; corner < 8; corner++) {
                double dx = (corner & 1) == 0 ? .000001 : .999999;
                double dz = (corner & 2) == 0 ? .000001 : .999999;
                double dy = (corner & 4) == 0 ? .000001 : .999999;
                for (int i = 0; i <= 32; i++) {
                    double t = i / 32.;
                    var cell = new CoverageFootprint.Cell(
                            (int) Math.floor((cx + 1 - dx) * (1 - t) + (x + (w + 1) * dx) * t),
                            (int) Math.floor((cz + dz) * (1 - t) + (z + (d + 1) * dz) * t));
                    int height = (int) Math.floor((cy + 1 - dy) * (1 - t) + (y + (h + 1) * dy) * t);
                    var band = request.band(cell);
                    assertTrue(band.first() <= height - 1 && band.last() >= height + 1);
                    assertTrue(band.first() >= Math.min(cy, y) - 1 && band.last() <= Math.max(cy, y + h) + 1);
                }
            }
        }
    }

    @Test void noPartialOrPreviousFrameCreditAndChangedOwnershipDropsAllAnswers() {
        var queue = new CoverageRequests(4, 64, 128); var owner = new Object();
        var missing = new AtomicInteger(1);
        CoverageRequests.Probe probe = (cell, bounds) -> cell.x() == missing.get() ? CoverageColumns.State.UNKNOWN : CoverageColumns.State.EMPTY;
        queue.begin(1, owner); assertFalse(queue.ready("ship", bounds(4), probe));
        missing.set(-100); assertFalse(queue.ready("ship", bounds(4), probe));
        queue.begin(2, owner); assertTrue(queue.ready("ship", bounds(4), probe));
        missing.set(1); queue.begin(3, owner); assertFalse(queue.ready("ship", bounds(4), probe));
        queue.begin(4, new Object()); assertEquals(0, queue.size());
        assertFalse(queue.ready("ship", bounds(4), probe));
    }

    @Test void boundedQueueRotatesDeferredWorkAndEvictsWithoutVisibleFallback() {
        var queue = new CoverageRequests(2, 16, 16); var owner = new Object();
        CoverageRequests.Probe probe = (cell, bounds) -> CoverageColumns.State.READY;
        // Ten cells fit once but cannot be serviced twice in the 16-cell frame.
        queue.begin(1, owner);
        assertTrue(queue.ready("a", bounds(9), probe));
        assertFalse(queue.ready("b", bounds(9), probe));
        assertEquals(10, queue.reads());
        queue.begin(2, owner);
        assertTrue(queue.ready("b", bounds(9), probe));
        assertEquals(10, queue.reads());
        queue.ready("c", bounds(1000), probe); assertEquals(2, queue.size());
        queue.begin(3, owner); assertFalse(queue.ready("c", bounds(1000), probe));
        queue.clear(); assertEquals(0, queue.size());
    }
}
