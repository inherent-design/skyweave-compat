package design.inherent.skyweavecompat.beyond;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NativeSampleWindowTest {
    @Test void preservesEveryNativePhaseAndOnlyTheOriginalEndpoint() {
        for (int start : new int[]{Integer.MIN_VALUE + 128, -30_000_000, -11, 0, 30_000_000, Integer.MAX_VALUE - 128})
            for (int span : new int[]{0, 1, 2, 3, 11, 34, 64})
                for (int stride : new int[]{1, 2, 3, 4, 16, 1000})
                    for (int offset = -8; offset <= 72; offset += 5)
                        for (int height : new int[]{1, 2, 3, 5, 17, 40}) {
                            int end = start + span, lower = start + offset, upper = lower + height;
                            // Independent oracle: test membership at every integer, not ceil/floor arithmetic.
                            var expected = new ArrayList<Integer>();
                            for (long y = start; y <= end; y++)
                                if ((y - start) % stride == 0 || y == end)
                                    if (y >= lower && y < upper) expected.add((int)y);
                            var window = NativeSampleWindow.intersect(start, end, stride, lower, upper);
                            assertEquals(expected, enumerate(window, stride),
                                    () -> List.of(start, end, stride, lower, upper, window).toString());
                        }
    }

    @Test void clippedUpperBoundDoesNotBecomeANewSample() {
        assertEquals(List.of(4, 8), enumerate(NativeSampleWindow.intersect(0, 11, 4, 3, 10), 4));
        assertEquals(List.of(11), enumerate(NativeSampleWindow.intersect(0, 11, 4, 9, 12), 4));
        assertEquals(List.of(), enumerate(NativeSampleWindow.intersect(0, 11, 4, 9, 11), 4));
        assertEquals(new NativeSampleWindow(Integer.MIN_VALUE + 10, Integer.MAX_VALUE - 10),
                NativeSampleWindow.intersect(Integer.MIN_VALUE, Integer.MAX_VALUE, 1, Integer.MIN_VALUE + 10, Integer.MAX_VALUE - 9));
    }

    private static List<Integer> enumerate(NativeSampleWindow window, int stride) {
        var actual = new ArrayList<Integer>();
        for (long y = window.first(); y <= window.last();) {
            actual.add((int)y);
            if (y == window.last()) break;
            y = Math.min(y + stride, window.last());
        }
        return actual;
    }
}
