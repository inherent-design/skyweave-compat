package design.inherent.skyweavecompat.rendering;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SsrdProjectionTest {
    @Test void depthConversionPreservesCameraAndDoesNotMutateNativeMatrices() {
        var pure = new Matrix4f().perspective(1.1f, 1.7f, .05f, 10000);
        var level = new Matrix4f(pure).translate(.2f, -.3f, .01f);
        var saved = new Matrix4f(level);
        for (boolean signed : new boolean[]{true, false}) {
            var changed = SsrdProjection.match(level, pure, true, signed);
            var point = new Vector4f(2, 3, -50, 1);
            var before = level.transform(new Vector4f(point));
            var after = changed.transform(new Vector4f(point));
            assertEquals(before.x, after.x); assertEquals(before.y, after.y); assertEquals(before.w, after.w);
            assertEquals(signed ? -before.z : before.w - before.z, after.z, .00001f);
            assertEquals(saved, level); assertEquals(pure, SsrdProjection.match(pure, pure, false, signed));
        }
    }

    @Test void alreadyReversedAndMissingPureProjectionRetainExpectedDepth() {
        var reverse = new Matrix4f().zero().m00(2).m11(3).m23(-1).m32(.05f);
        assertEquals(reverse, SsrdProjection.match(reverse, reverse, true, false));
        assertEquals(reverse, SsrdProjection.match(reverse, null, true, false));
        var restored = SsrdProjection.match(reverse, reverse, false, false);
        assertEquals(-1, restored.m22()); assertEquals(-.05f, restored.m32());
    }
}
