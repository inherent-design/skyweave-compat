/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection.client;

import org.joml.Vector3d;
import org.joml.Vector4f;

/** Capture coordinates belong to the image, even when a sibling takes its old array index. */
record MirrorFrame(long generation, long oldest, double x, double y, double z) {
    MirrorFrame(long generation, long oldest, Vector3d eye) {
        this(generation, oldest, eye.x, eye.y, eye.z);
    }

    // Inverse map from the current aperture into the captured off-axis perspective.
    // Multiply by sampled window depth in the shader. Points on the glass stay fixed.
    Vector4f drift(MirrorView plane, Vector3d eye) {
        double distance = plane.depth(eye);
        double captured = plane.nx()*x + plane.nz()*z - plane.plane();
        if (distance < .06 || captured < .06) return new Vector4f();
        double near = captured + .002;
        double span = 1 - near / Math.max(48, near + 32);
        double zoom = (captured - distance) / distance;
        double u = -plane.nz()*eye.x + plane.nx()*eye.z - plane.left();
        double v = eye.y - plane.bottom();
        double dx = -plane.nz()*(x-eye.x) + plane.nx()*(z-eye.z);
        return new Vector4f((float)((dx - zoom*u)*span/plane.width()),
                (float)((y-eye.y - zoom*v)*span/plane.height()), (float)(zoom*span), 0);
    }
}
