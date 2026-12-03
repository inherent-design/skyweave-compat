/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client.fwa;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

class CauldronSurfaceTest {
    private static BakedQuad quad(float minX, float maxX, float y, float minZ, float maxZ) {
        int[] data = new int[32];
        float[][] points = {{minX, y, minZ}, {minX, y, maxZ}, {maxX, y, maxZ}, {maxX, y, minZ}};
        for (int i = 0; i < 4; i++) for (int j = 0; j < 3; j++) data[8 * i + j] = Float.floatToRawIntBits(points[i][j]);
        return new BakedQuad(data, 1, Direction.UP, null, false);
    }
    private static CauldronSnapshot snapshot(BakedQuad... quads) {
        var surface = java.util.Arrays.stream(quads).map(q -> new CauldronSnapshot.Quad(q, 0x3f76e4)).toList();
        return new CauldronSnapshot(null, .9375, 1, List.of(new CauldronSnapshot.Layer(null, List.of(), surface)));
    }

    @Test void readsNativePlaneAndBoundsWithoutMutatingItsVertices() {
        var q = quad(.125f, .875f, .9375f, .125f, .875f);
        var before = q.getVertices().clone();
        var plane = CauldronSurface.from(snapshot(q, q)).orElseThrow();
        assertEquals(.9375, plane.y());
        assertEquals(new RippleClip.Bounds(.125, .875, .125, .875), plane.bounds());
        assertArrayEquals(before, q.getVertices());
    }

    @Test void refusesMissingIrregularSlopedOrDisjointSurfaces() {
        assertTrue(CauldronSurface.from(snapshot()).isEmpty());
        var q = quad(.125f, .875f, .9375f, .125f, .875f);
        q.getVertices()[1] = Float.floatToRawIntBits(.8f);
        assertTrue(CauldronSurface.from(snapshot(q)).isEmpty());
        q = quad(.125f, .875f, .9375f, .125f, .875f);
        q.getVertices()[0] = Float.floatToRawIntBits(.5f);
        assertTrue(CauldronSurface.from(snapshot(q)).isEmpty());
        assertTrue(CauldronSurface.from(snapshot(quad(.1f, .4f, .9f, .1f, .9f),
                quad(.6f, .9f, .9f, .1f, .9f))).isEmpty());
        q = quad(.125f, .875f, .9375f, .125f, .875f);
        q.getVertices()[9] = Float.floatToRawIntBits(Float.NaN);
        assertTrue(CauldronSurface.from(snapshot(q)).isEmpty());
    }

    @Test void followsTheActualSubmittedPoseAndSurfaceOffsetRatherThanSamplingAnotherClock() {
        var nativePlane = CauldronSurface.from(snapshot(quad(.125f, .875f, .9375f, .125f, .875f))).orElseThrow();
        var pose = new Matrix4f().translation(-3.25f, -64.5f, 2.75f);
        var plane = nativePlane.presented(pose, 3.25, 4.5, -2.75, -.06807311444092).orElseThrow();
        assertEquals(-59.13057311444092, plane.y(), 1e-12);
        assertEquals(nativePlane.bounds(), plane.bounds());
        assertEquals(-64.5f, pose.m31());
        assertTrue(nativePlane.presented(new Matrix4f().rotateY(.4f), 0, 0, 0, 0).isEmpty());
        assertTrue(nativePlane.presented(new Matrix4f().scale(2), 0, 0, 0, 0).isEmpty());
    }
}
