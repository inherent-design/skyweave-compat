package design.inherent.skyweavecompat.rendering;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/** Convert only clip-space depth; preserve SSRD's camera, view bob, and horizontal projection. */
public final class SsrdProjection {
    private SsrdProjection() {}

    public static Matrix4f match(Matrix4fc level, Matrix4fc pure, boolean reverse, boolean signedDepth) {
        var result = new Matrix4f(level);
        boolean sourceReverse = Math.abs((pure == null ? level : pure).m22()) < .1f;
        if (sourceReverse != reverse) {
            // Reverse signed clip depth by -z, or unsigned clip depth by w-z.
            result.m02((signedDepth ? 0 : level.m03()) - level.m02());
            result.m12((signedDepth ? 0 : level.m13()) - level.m12());
            result.m22((signedDepth ? 0 : level.m23()) - level.m22());
            result.m32((signedDepth ? 0 : level.m33()) - level.m32());
        }
        return result;
    }
}
