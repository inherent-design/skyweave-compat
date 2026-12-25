package design.inherent.skyweavecompat.beyond;

import java.util.HashSet;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PackedContactGridTest {
    @Test void admittedCartesianPositionsHaveDistinctNativeKeysAcrossSignedBoundaries() {
        for (int x : new int[]{-30_000_000, -3, 0, 30_000_000})
            for (int y : new int[]{-2049, -2, 2047}) {
                assertTrue(PackedContactGrid.unique(x, y, -3, x + 7, y + 6, 5, 4));
                var keys = new HashSet<Long>();
                for (int dx = 0; dx < 8; dx++) for (int dy = 0; dy < 7; dy++) for (int z = -3; z <= 5; z++)
                    assertTrue(keys.add(BlockPos.asLong(x + dx, y + dy, z)));
                assertEquals(8 * 7 * 9, keys.size());
            }
    }
    @Test void nativePackingAliasesAndUnrepresentableTerminalStepsKeepOriginalDeduplication() {
        assertEquals(BlockPos.asLong(0, 0, 0), BlockPos.asLong(1 << 26, 0, 0));
        assertEquals(BlockPos.asLong(0, 0, 0), BlockPos.asLong(0, 1 << 12, 0));
        assertFalse(PackedContactGrid.unique(0, 0, 0, 1 << 26, 0, 0, 1));
        assertFalse(PackedContactGrid.unique(0, 0, 0, 0, 1 << 12, 0, 1));
        assertFalse(PackedContactGrid.unique(0, 0, 0, 0, 0, 1 << 26, 1));
        assertFalse(PackedContactGrid.unique(1, 0, 0, 0, 0, 0, 1));
        assertFalse(PackedContactGrid.unique(Integer.MIN_VALUE, 0, 0, Integer.MAX_VALUE, 0, 0, 1));
        assertFalse(PackedContactGrid.unique(Integer.MAX_VALUE, 0, 0, Integer.MAX_VALUE, 0, 0, 1));
        assertFalse(PackedContactGrid.unique(Integer.MAX_VALUE - 3, 0, 0, Integer.MAX_VALUE - 1, 0, 0, 4));
        assertFalse(PackedContactGrid.unique(0, 0, 0, 1, 1, 1, 0));
        assertTrue(PackedContactGrid.unique(0, 0, 0, (1 << 26) - 1, (1 << 12) - 1, (1 << 26) - 1, 1));
    }
}
