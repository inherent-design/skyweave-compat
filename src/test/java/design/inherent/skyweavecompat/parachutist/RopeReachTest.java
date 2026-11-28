package design.inherent.skyweavecompat.parachutist;

import java.util.List;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RopeReachTest {
    @Test void usesSegmentsAndIncludesTheActualReachBoundary() {
        var points = List.of(new Vector3d(0, 0, 0), new Vector3d(0, 10, 0));
        assertTrue(RopeReach.near(points, 4.5, 5, 0, 4.5));
        assertFalse(RopeReach.near(points, 4.5001, 5, 0, 4.5));
        assertFalse(RopeReach.near(points, 0, 15, 0, 4.5));
        assertTrue(RopeReach.near(points, 0, 14.5, 0, 4.5));
    }

    @Test void preservesNativeDuplicatedFirstPointButRejectsAnEmptyLine() {
        var a = new Vector3d(0, 10, 0);
        assertTrue(RopeReach.near(List.of(a, a, new Vector3d(0, 0, 0)), 0, 5, 0, 0));
        assertFalse(RopeReach.near(List.of(a, a), 0, 10, 0, 1));
        assertFalse(RopeReach.near(List.of(a), 0, 10, 0, 1));
        assertFalse(RopeReach.near(List.of(), 0, 0, 0, 1));
    }

    @Test void rejectsUnknownPointsEvenAfterAnAlreadyNearSegment() {
        assertFalse(RopeReach.near(List.of(new Vector3d(), new Vector3d(0, 10, 0),
                new Vector3d(Double.NaN, 0, 0)), 0, 5, 0, 1));
        assertFalse(RopeReach.near(List.of(new Vector3d(-Double.MAX_VALUE, 0, 0),
                new Vector3d(Double.MAX_VALUE, 0, 0)), 0, 0, 0, 1));
    }

    @Test void refusesInvalidActorAndReachInputs() {
        var points = List.of(new Vector3d(), new Vector3d(0, 10, 0));
        assertFalse(RopeReach.near(points, Double.NaN, 5, 0, 1));
        assertFalse(RopeReach.near(points, 0, 5, 0, -1));
        assertFalse(RopeReach.near(points, 0, 5, 0, Double.POSITIVE_INFINITY));
    }

    @Test void readsThePublishedWorldFrameWithoutAnIslandOffset() {
        var points = List.of(new Vector3d(29_999_990, -500, -29_999_990),
                new Vector3d(29_999_990, 700, -29_999_990));
        assertTrue(RopeReach.near(points, 29_999_992, 300, -29_999_990, 2));
        assertFalse(RopeReach.near(points, 2, 300, 0, 2));
    }
}
