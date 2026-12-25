package design.inherent.reflection.client;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BounceTest {
    @Test void opposedMirrorsAlternateWithoutMovingTheOriginalEye() {
        var front=new MirrorView(0,-1,-3,-2,0,5,4);
        var back=new MirrorView(0,1,-2,-3,0,5,4);
        var eye=new Vector3d(.5,1.62,.5);
        var first=front.reflect(eye);
        var second=back.reflect(first);
        assertEquals(5.5,first.z);
        assertEquals(-9.5,second.z);
        assertEquals(15.5,front.reflect(second).z);
        assertEquals(.5,eye.z);
        assertTrue(front.projection(eye).rotate(front.rotation()).testPoint(0,0,-7.5f));
        assertFalse(front.projection(eye).rotate(front.rotation()).testPoint(0,0,-1));
        var next=eye;
        for(int i=0;i<16;i++) {
            var mirror=(i&1)==0?front:back;
            var origin=mirror.reflect(next);
            var clip=mirror.projection(next).rotate(mirror.rotation());
            assertTrue(clip.testPoint(0,0,(float)(.5-origin.z)));
            assertFalse(clip.testPoint(0,0,(float)(origin.z>0?3.5-origin.z:-2.5-origin.z)));
            next=origin;
        }
        assertThrows(IllegalArgumentException.class,()->back.projection(new Vector3d(0,0,260)));
    }
}
