package design.inherent.skyweavecompat.terrain;

import java.util.HashSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OreOriginTest {
    @Test void distinctBoundedOffsetsDoNotDependOnTraversalOrder() {
        for (int radius = 1; radius <= 8; radius++) for (long key = -256; key < 256; key++) {
            var seen = new HashSet<Integer>();
            for (int slot = 0; slot < 3; slot++) {
                int packed = OreOrigin.offset(key,radius,slot);
                int dx = packed >> 16;
                int dz = (short)packed;
                assertTrue(seen.add(packed));
                assertTrue(dx * dx + dz * dz <= radius * radius);
                assertNotEquals(0,packed);
            }
            for (int slot = 2; slot >= 0; slot--) assertTrue(seen.remove(OreOrigin.offset(key,radius,slot)));
        }
    }
}
