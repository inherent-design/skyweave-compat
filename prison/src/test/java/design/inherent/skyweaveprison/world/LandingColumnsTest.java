/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static design.inherent.skyweaveprison.world.LandingColumns.*;

class LandingColumnsTest {
    private MainIslands.Main main(int x,int z,int extent) {
        return new MainIslands.Main(new MainIslands.Key(-1,2,42),x,100,z,x-extent,80,z-extent,x+extent,130,z+extent);
    }

    @Test void triesAdjacentGroundAndRetainsEarlierEvenOffsetsWithoutExtraTickets() {
        for (int x=-16;x<16;x++) for (int z=-16;z<16;z++) {
            var island=main(x,z,12);
            var options=candidates(island);
            assertEquals(new Column(x,z),options.getFirst());
            assertEquals(options,candidates(island));
            assertEquals(options.size(),new HashSet<>(options).size());
            assertTrue(options.size()<=65);
            int last=-1;
            for (var c:options) {
                assertEquals(x>>4,c.x()>>4);
                assertEquals(z>>4,c.z()>>4);
                int dx=c.x()-x,dz=c.z()-z;
                assertTrue(dx*dx+dz*dz>=last);
                last=dx*dx+dz*dz;
            }
            for (int dx=-6;dx<=6;dx++) for (int dz=-6;dz<=6;dz++) {
                if ((x+dx>>4)!=(x>>4) || (z+dz>>4)!=(z>>4)) continue;
                if (Math.abs(dx)<=2&&Math.abs(dz)<=2 || dx%2==0&&dz%2==0)
                    assertTrue(options.contains(new Column(x+dx,z+dz)));
            }
        }
    }

    @Test void neverApprovesAColumnOutsideTheAcceptedIsland() {
        assertEquals(List.of(new Column(-140,-171)),candidates(main(-140,-171,0)));
        var options=candidates(main(-140,-171,1));
        assertEquals(9,options.size());
        assertTrue(options.contains(new Column(-139,-170)));
        assertThrows(UnsupportedOperationException.class,options::clear);
    }
}
