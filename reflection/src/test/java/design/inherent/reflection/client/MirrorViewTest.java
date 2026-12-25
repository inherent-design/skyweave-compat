/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection.client;

import java.util.List;
import org.joml.Vector3d;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MirrorViewTest {
    @Test void visibleCaptureUsesFrameBudgetAndBacksOffUnderLoad() {
        assertEquals(33_333_333L,MirrorView.intervalNanos(2_000_000));
        assertEquals(48_000_000L,MirrorView.intervalNanos(12_000_000));
        assertEquals(66_666_666L,MirrorView.intervalNanos(20_000_000));
        assertEquals(90_000_000L,MirrorView.intervalNanos(45_000_000));
    }

    @Test void allFourWallsProjectTheSameApertureAndRejectBehindWallGeometry() {
        for(int[] axis : List.of(new int[]{1,0},new int[]{0,1},new int[]{-1,0},new int[]{0,-1})) {
            int x=axis[0],z=axis[1];
            var wall=new MirrorView(x,z,-1000000,65534,74,6,2);
            for(double d : new double[]{.08,1.5,11.9}) for(int offset:new int[]{-2,2,7}) {
                var eye=wall.point(offset,1).add(d*x,.4,d*z);
                var reflected=wall.reflect(eye);
                assertEquals(-d,wall.depth(reflected),1e-8);
                var clip=wall.projection(eye).rotate(wall.rotation());
                for(int u=0;u<=6;u++) for(int v=0;v<=2;v++) {
                    var p=wall.point(u,v).sub(reflected);
                    var hit=clip.transform(new Vector4f((float)p.x,(float)p.y,(float)p.z,1));
                    assertEquals(2*u/6f-1,hit.x/hit.w,.0002);
                    assertEquals(v-1,hit.y/hit.w,.0002);
                    assertTrue(hit.z < -hit.w);
                    var visible=clip.transform(new Vector4f((float)p.x+.02f*x,(float)p.y,(float)p.z+.02f*z,1));
                    assertTrue(visible.z > -visible.w);
                }
            }
            assertThrows(IllegalArgumentException.class,()->wall.projection(wall.point(1,1)));
        }
    }

    @Test void aBrokenSurfaceDoesNotReflectAcrossTheHole() {
        int[] mask=new int[16];
        mask[0]=mask[1]=63;
        assertEquals(1,CeilingMesh.partition(mask).size());
        mask[1]=59;
        var faces=CeilingMesh.partition(mask);
        assertEquals(11,faces.stream().mapToInt(f->(f.endZ()-f.z())*(f.endX()-f.x())).sum());
        assertFalse(faces.stream().anyMatch(f->f.x()<=2 && f.endX()>2 && f.endZ()>1));
    }
}
