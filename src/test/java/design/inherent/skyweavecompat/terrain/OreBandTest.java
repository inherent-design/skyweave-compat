package design.inherent.skyweavecompat.terrain;

import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OreBandTest {
    private final OreBand band = new OreBand(10, 16, 64, 0, 0, 3, 8);

    @Test void recordedAnchorAndRejectedDraws() {
        var frame = new GeologicalFrame(-34, 247);
        assertArrayEquals(new int[]{-34,-20,43,81,120},
                IntStream.of(-64,-58,-32,-16,0).map(r -> band.map(frame, r)).toArray());
        assertEquals(-34, frame.toWorld(-64));
        assertThrows(IllegalArgumentException.class, () -> band.map(frame,-65));
        assertThrows(IllegalArgumentException.class, () -> band.map(frame,320));
        assertTrue(band.origins(frame,-35).isEmpty());
        assertEquals(0,band.map(new GeologicalFrame(0,401),-64));
        assertEquals(216,band.map(new GeologicalFrame(0,401),0));
    }

    @Test void everySpanRetainsBottomAndExactInverseIntervals() {
        for (int span = 2; span < 896; span++) {
            var frame = new GeologicalFrame(-128,span-127);
            int prior = Integer.MIN_VALUE;
            for (int r = -64; r < 320; r++) {
                int y = band.map(frame,r);
                assertTrue(y >= prior);
                prior = y;
                assertEquals(frame.toWorld(r),OreBand.REFERENCE.map(frame,r));
                int lift = y - frame.toWorld(r);
                assertTrue(lift >= 0 && lift <= 16);
                if (r == -64) assertEquals(0,lift);
                if (r >= 0) assertEquals(Math.min(16,span / 20),lift);
                var range = band.origins(frame,y).orElseThrow();
                assertTrue(range.first() <= r && range.last() >= r);
                assertEquals(y,band.map(frame,range.first()));
                assertEquals(y,band.map(frame,range.last()));
                if (range.first() > -64) assertTrue(band.map(frame,range.first()-1) < y);
                if (range.last() < 319) assertTrue(band.map(frame,range.last()+1) > y);
            }
        }
    }

    @Test void coverIsInclusiveAndBudgetsAreStrict() {
        assertTrue(band.covered(-32,31,-32));
        assertTrue(band.covered(-32,31,31));
        var band = new OreBand(10,16,64,16,8,3,8);
        assertTrue(band.covered(-32,31,-24));
        assertTrue(band.covered(-32,31,15));
        assertFalse(band.covered(-32,31,16));
        assertFalse(band.covered(-32,31,-25));
        assertFalse(band.covered(-32,30,0));
        assertThrows(IllegalArgumentException.class, () -> new OreBand(50,48,64,16,8,3,8));
        assertThrows(IllegalArgumentException.class, () -> new OreBand(15,48,64,16,8,4,8));
        assertThrows(IllegalArgumentException.class, () -> new OreBand(15,48,64,16,8,3,9));
    }
}
