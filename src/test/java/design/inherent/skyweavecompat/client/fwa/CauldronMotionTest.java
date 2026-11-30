package design.inherent.skyweavecompat.client.fwa;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class CauldronMotionTest {
    @Test void fillAndDrainRetainNativeEndpointHeightsForTheirDifferentGeometryFrames() {
        double empty = .25, potion = .5625;
        assertEquals(empty, potion + CauldronMotion.offset(empty, potion, potion, 0));
        assertEquals(potion, potion + CauldronMotion.offset(empty, potion, potion, 1));
        assertEquals(potion, potion + CauldronMotion.offset(potion, empty, potion, 0));
        assertEquals(empty, potion + CauldronMotion.offset(potion, empty, potion, 1));
    }
    @Test void geometryChoiceDoesNotChangeTheAnimatedWorldHeight() {
        for (double progress : new double[] {-.1, 0, .2, .7, 1, 1.1}) {
            double a = .5625 + CauldronMotion.offset(.5625, .9375, .5625, progress);
            double b = .9375 + CauldronMotion.offset(.5625, .9375, .9375, progress);
            assertEquals(a, b, 1e-12);
        }
    }
    @Test void nativeEasingOvershootIsPreservedInsteadOfClamped() {
        assertTrue(.9375 + CauldronMotion.offset(.25, .9375, .9375, 1.1) > .9375);
        assertTrue(.9375 + CauldronMotion.offset(.25, .9375, .9375, -.1) < .25);
    }
}
