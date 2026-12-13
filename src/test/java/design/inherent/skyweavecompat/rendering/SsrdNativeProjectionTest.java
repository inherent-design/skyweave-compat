package design.inherent.skyweavecompat.rendering;

import com.seibel.distanthorizons.api.objects.math.DhApiMat4f;
import com.seibel.distanthorizons.core.util.math.DhMat4f;
import java.lang.reflect.Method;
import net.ranold.ssrd.SSRDState;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import static org.junit.jupiter.api.Assertions.*;

/** Executes the actual reviewed upstream method; no GL, native frame, or cost claim. */
class SsrdNativeProjectionTest {
    private static Method hook() throws Exception {
        var method = Class.forName("net.ranold.ssrd.mixin.DHRenderUtilProjMixin")
                .getDeclaredMethod("ssd$useLevelProjection", CallbackInfo.class, DhApiMat4f.class);
        method.setAccessible(true);
        return method;
    }

    @Test void nativeAffineConversionMatchesTargetDepthAndRetainsCameraAcrossConventions() throws Exception {
        var hook = hook();
        var savedLevel = SSRDState.LEVEL_PROJ_MATRIX;
        var savedPure = SSRDState.PURE_PROJ_MATRIX;
        float saved22 = SSRDState.DH_DEPTH_M22, saved32 = SSRDState.DH_DEPTH_M32;
        boolean savedValid = SSRDState.DH_DEPTH_VALID;
        try {
            for (boolean sourceUnsigned : new boolean[]{false, true})
                for (boolean sourceReverse : new boolean[]{false, true})
                    for (boolean targetUnsigned : new boolean[]{false, true})
                        for (boolean targetReverse : new boolean[]{false, true})
                            for (boolean bob : new boolean[]{false, true}) {
                                var pure = perspective(sourceUnsigned, sourceReverse);
                                var target = perspective(targetUnsigned, targetReverse);
                                var view = bob ? new Matrix4f().translate(.2f, -.3f, .01f).rotateZ(.03f) : new Matrix4f();
                                var level = new Matrix4f(pure).mul(view);
                                var original = new Matrix4f(level);
                                var dh = new DhMat4f(target);
                                SSRDState.LEVEL_PROJ_MATRIX = level;
                                SSRDState.PURE_PROJ_MATRIX = pure;
                                SSRDState.DH_DEPTH_VALID = false;
                                hook.invoke(null, new CallbackInfo("setDhProjectionMatrix", false), dh);
                                var actual = joml(dh);
                                for (float depth : new float[]{.1f, 1, 50, 1000}) {
                                    var point = new Vector4f(.01f, .02f, -depth, 1);
                                    var before = level.transform(new Vector4f(point));
                                    var after = actual.transform(new Vector4f(point));
                                    var expected = new Matrix4f(target).mul(view).transform(new Vector4f(point));
                                    assertEquals(before.x, after.x, .0001f);
                                    assertEquals(before.y, after.y, .0001f);
                                    assertEquals(before.w, after.w, .0001f);
                                    assertEquals(expected.z / expected.w, after.z / after.w, .0001f);
                                }
                                assertEquals(original, level, "upstream must not mutate the camera projection");
                                assertTrue(SSRDState.DH_DEPTH_VALID);
                                assertEquals(target.m22(), SSRDState.DH_DEPTH_M22);
                                assertEquals(target.m32(), SSRDState.DH_DEPTH_M32);
                            }
            for (int missing = 0; missing < 3; missing++) {
                SSRDState.LEVEL_PROJ_MATRIX = missing == 0 ? null : new Matrix4f();
                SSRDState.PURE_PROJ_MATRIX = missing == 1 ? null : new Matrix4f();
                SSRDState.DH_DEPTH_VALID = false;
                var unchanged = new DhMat4f(perspective(false, false));
                var expected = joml(unchanged);
                hook.invoke(null, new CallbackInfo("setDhProjectionMatrix", false), unchanged);
                assertEquals(expected, joml(unchanged));
                assertFalse(SSRDState.DH_DEPTH_VALID);
            }
        } finally {
            SSRDState.LEVEL_PROJ_MATRIX = savedLevel;
            SSRDState.PURE_PROJ_MATRIX = savedPure;
            SSRDState.DH_DEPTH_M22 = saved22;
            SSRDState.DH_DEPTH_M32 = saved32;
            SSRDState.DH_DEPTH_VALID = savedValid;
        }
    }

    private static Matrix4f perspective(boolean unsigned, boolean reverse) {
        return new Matrix4f().perspective(1.1f, 1.7f, reverse ? 10000 : .05f, reverse ? .05f : 10000, unsigned);
    }

    private static Matrix4f joml(DhApiMat4f matrix) {
        return new Matrix4f(matrix.m00, matrix.m10, matrix.m20, matrix.m30,
                matrix.m01, matrix.m11, matrix.m21, matrix.m31,
                matrix.m02, matrix.m12, matrix.m22, matrix.m32,
                matrix.m03, matrix.m13, matrix.m23, matrix.m33);
    }
}
