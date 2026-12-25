/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection.client;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;

/** Wall coordinates are world up and camera right when looking out from behind the mirror. */
record MirrorView(int nx,int nz,double plane,int left,int bottom,int width,int height) {
    MirrorView {
        if (Math.abs(nx)+Math.abs(nz)!=1 || width<1 || height<1 || width>16 || height>16)
            throw new IllegalArgumentException("Expected a bounded vertical plane");
    }

    // Start-to-start budget. Reserve at least one capture's cost for the main view
    // even when a slow frame makes the normal 15–30 Hz target unattainable.
    static long intervalNanos(long cost) {
        return intervalNanos(cost,30);
    }

    static long intervalNanos(long cost,int rate) {
        return Math.max(cost*2,Math.clamp(cost*4,1_000_000_000L/rate,2_000_000_000L/rate));
    }

    double depth(Vector3d eye) { return nx*eye.x+nz*eye.z-plane; }

    Vector3d reflect(Vector3d eye) {
        double d=depth(eye);
        return new Vector3d(eye.x-2*nx*d,eye.y,eye.z-2*nz*d);
    }

    Quaternionf rotation() {
        return new Quaternionf().rotationY((float)Math.atan2(nx,-nz));
    }

    Vector3d point(int u,int v) {
        return new Vector3d(nx*plane-nz*(left+u),bottom+v,nz*plane+nx*(left+u));
    }

    Matrix4f projection(Vector3d eye) {
        double d=depth(eye);
        if(d<0.06 || d>256) throw new IllegalArgumentException("Eye outside mirror range");
        double x=left+nz*eye.x-nx*eye.z,y=bottom-eye.y;
        // The glass itself is the near plane. Clip the wall and everything
        // behind it without widening the aperture at oblique angles.
        double near=d+.002,k=near/d;
        return new Matrix4f().setFrustum((float)(x*k),(float)((x+width)*k),
                (float)(y*k),(float)((y+height)*k),(float)near,(float)Math.max(48,near+32));
    }
}
