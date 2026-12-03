/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client.fwa;

import static org.junit.jupiter.api.Assertions.*;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class RippleClipTest {
    private static final RippleClip.Bounds BASIN = new RippleClip.Bounds(.125, .875, .125, .875);
    private static Quaternionf horizontal(float yaw) {
        return new Quaternionf().rotateY(yaw).rotateX((float) (Math.PI / 2));
    }

    @Test void clipsNativeForwardAndBackFacesWhileKeepingTheOriginalTextureScale() {
        for (int turn = 0; turn < 4; turn++) for (boolean back : new boolean[]{false, true}) {
            var q = horizontal((float) (turn * Math.PI / 2));
            var before = new Quaternionf(q);
            for (int x : new int[]{-1, 1}) for (int y : new int[]{-1, 1}) {
                float u = (back ? x > 0 : x < 0) ? .8f : .2f;
                float v = y < 0 ? .9f : .1f;
                var c = RippleClip.crop(BASIN, q, .5, .5, .6f, x, y, u, v, .2f, .8f, .1f, .9f).orElseThrow();
                // Consume the adjusted arguments with the same JOML operation as the original native vertex.
                var point = new Vector3f(c.xOffset(), c.yOffset(), 0).rotate(q).mul(.6f).add(.5f, 0, .5f);
                assertTrue(point.x >= .125 - 2e-6 && point.x <= .875 + 2e-6, point.toString());
                assertTrue(point.z >= .125 - 2e-6 && point.z <= .875 + 2e-6, point.toString());
                assertEquals(.625 * x, c.xOffset(), 2e-6);
                assertEquals(.625 * y, c.yOffset(), 2e-6);
                assertEquals(.5 + (back ? 1 : -1) * .3 * c.xOffset(), c.u(), 2e-6);
                assertEquals(.5 - .4 * c.yOffset(), c.v(), 2e-6);
            }
            assertEquals(before, q);
        }
    }

    @Test void leavesAnUncroppedNativeCornerExact() {
        for (int x : new int[]{-1, 1}) for (int y : new int[]{-1, 1}) {
            var corner = new RippleClip.Corner(x, y, x < 0 ? 1 : 0, y < 0 ? 1 : 0);
            assertEquals(corner, RippleClip.crop(BASIN, horizontal(0), .5, .5, .2f,
                    x, y, corner.u(), corner.v(), 0, 1, 0, 1).orElseThrow());
        }
    }

    @Test void asymmetricEdgeCroppingDoesNotMoveTheOppositeNativeEdgeOrMirrorUvs() {
        var q = horizontal(0);
        var left = RippleClip.crop(BASIN, q, .2, .5, .2f, -1, -1, .8f, .9f, .2f, .8f, .1f, .9f).orElseThrow();
        var right = RippleClip.crop(BASIN, q, .2, .5, .2f, 1, -1, .2f, .9f, .2f, .8f, .1f, .9f).orElseThrow();
        assertEquals(-.375, left.xOffset(), 2e-6);
        assertEquals(.6125, left.u(), 2e-6);
        assertEquals(1, right.xOffset());
        assertEquals(.2f, right.u());
    }

    @Test void unsupportedPlanesAndMalformedInputsStayOutsideTheAdjustment() {
        for (var q : new Quaternionf[]{new Quaternionf(), horizontal(.4f), new Quaternionf(0, 0, 0, 0),
                new Quaternionf(Float.NaN, 0, 0, 1)})
            assertTrue(RippleClip.crop(BASIN, q, .5, .5, .6f, -1, -1, 1, 1, 0, 1, 0, 1).isEmpty());
        for (float size : new float[]{0, -1, Float.NaN, Float.POSITIVE_INFINITY})
            assertTrue(RippleClip.crop(BASIN, horizontal(0), .5, .5, size, -1, -1, 1, 1, 0, 1, 0, 1).isEmpty());
        assertTrue(RippleClip.crop(BASIN, horizontal(0), Double.NaN, .5, .6f, -1, -1, 1, 1, 0, 1, 0, 1).isEmpty());
        assertTrue(RippleClip.crop(BASIN, horizontal(0), .5, .5, .6f, 0, -1, 1, 1, 0, 1, 0, 1).isEmpty());
        assertTrue(RippleClip.crop(BASIN, horizontal(0), .5, .5, .6f, -1, -1, .4f, 1, 0, 1, 0, 1).isEmpty());
    }

    @Test void fullyOutsideLateLifetimeRipplesCollapseInsteadOfReappearingBeyondTheBasin() {
        var q = horizontal(0);
        for (int x : new int[]{-1, 1}) for (int y : new int[]{-1, 1}) {
            var c = RippleClip.crop(BASIN, q, .98, .5, .02f, x, y, x < 0 ? 1 : 0,
                    y < 0 ? 1 : 0, 0, 1, 0, 1).orElseThrow();
            var point = new Vector3f(c.xOffset(), c.yOffset(), 0).rotate(q).mul(.02f).add(.98f, 0, .5f);
            assertEquals(.875, point.x, 2e-6);
            assertTrue(point.z >= .125 && point.z <= .875);
            assertTrue(c.u() >= 0 && c.u() <= 1);
            assertTrue(c.v() >= 0 && c.v() <= 1);
        }
    }
}
