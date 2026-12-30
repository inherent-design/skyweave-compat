package design.inherent.skyweavecompat.rendering;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CoverageColumnsTest {
    @Test void matchingCountsDoNotHideAnUnfinishedLowerShelf() {
        var level = new Object();
        var shader = new Object();
        long low = CoverageBands.mask(112, 131);
        long high = CoverageBands.mask(472, 520);
        assertEquals(3L << 7, low);
        assertEquals(-1L, CoverageBands.mask(0, 1024));
        assertEquals(0, CoverageBands.mask(0, 0));
        for (int qx = 0; qx < 2; qx++) for (int qz = 0; qz < 2; qz++) {
            var seen = new long[64];
            seen[(qx * 4 + 3) * 8 + qz * 4 + 3] = low | high;
            var parent = new CoverageColumns(3, -256, -256, 4, new byte[4096])
                    .withBands(seen).ownedBy(level).withDefinition(shader);
            seen[(qx * 4 + 3) * 8 + qz * 4 + 3] = high;
            var base = new CoverageColumns(4, -256 + qx * 128, -256 + qz * 128, 2, new byte[4096], Long.MIN_VALUE)
                    .withDefinition(shader).ownedBy(level);
            long[] next = new long[64];
            Arrays.fill(next, high);
            var old = base.withBands(next);
            assertTrue(old.needsParent(parent, level, false));
            next[63] |= low;
            assertTrue(old.needsParent(parent, level, true)); // immutable displayed buffer
            assertFalse(base.withBands(next).needsParent(parent, level, true));
            assertFalse(old.withDefinition(new Object()).needsParent(parent, level, true));
            assertFalse(old.needsParent(parent, new Object(), true));
        }
    }

    @Test void aFinishedEmptyEditMayRetireAnOlderOccupiedRegion() {
        Object level = new Object(), shader = new Object();
        long[] masks = new long[64]; masks[0] = 1L;
        var parent = new CoverageColumns(8, 0, 0, 2, new byte[4096]).ownedBy(level).withDefinition(shader).withBands(masks);
        var empty = new CoverageColumns(9, 0, 0, 1, new byte[4096], 0).ownedBy(level).withDefinition(shader).withBands(new long[64]);
        assertFalse(empty.needsParent(parent, level, false));
        assertTrue(empty.needsParent(parent, level, true));
        var unrelated = new CoverageColumns(12, 128, 0, 1, new byte[4096]).ownedBy(level).withDefinition(shader).withBands(new long[64]);
        assertFalse(unrelated.needsParent(parent, level, true));
    }

    @Test void emptyNeedsEveryColumnAndOwnershipRetainsTheExactImmutableSource() {
        byte[] input = new byte[4096]; Arrays.fill(input, (byte) CoverageColumns.State.EMPTY.ordinal());
        var columns = new CoverageColumns(17, -64, -64, 1, input);
        input[0] = 0;
        assertEquals(CoverageColumns.State.EMPTY, columns.cell(-4, -4));
        var owner = new Object(); var owned = columns.ownedBy(owner);
        assertSame(owner, owned.owner()); assertSame(columns.source(), owned.source()); assertEquals(17, owned.section());
        assertEquals(CoverageColumns.State.UNKNOWN, columns.cell(-5, -4));
        input[15 * 64 + 15] = (byte) CoverageColumns.State.READY.ordinal();
        var incomplete = new CoverageColumns(17, -64, -64, 1, input);
        assertEquals(CoverageColumns.State.UNKNOWN, incomplete.cell(-4, -4));
        input[0] = (byte) CoverageColumns.State.EMPTY.ordinal();
        assertEquals(CoverageColumns.State.READY, new CoverageColumns(17, -64, -64, 1, input).cell(-4, -4));
    }

    @Test void definitionReplacementRetainsSourceButCannotMasqueradeAsTheOldRenderer() {
        var columns = new CoverageColumns(1, 0, 0, 1, new byte[4096]);
        var first = new Object(); var second = new Object(); var owner = new Object();
        var original = columns.withDefinition(first).ownedBy(owner);
        var replacement = original.withDefinition(second);
        assertSame(first, original.definition()); assertSame(second, replacement.definition());
        assertSame(original.source(), replacement.source()); assertSame(owner, replacement.owner());
        assertThrows(NullPointerException.class, () -> original.withDefinition(null));
    }

    @Test void coarseCellsAndMalformedObservationsStayBounded() {
        byte[] input = new byte[4096]; input[0] = (byte) CoverageColumns.State.EMPTY.ordinal();
        var columns = new CoverageColumns(1, 0, 0, 32, input);
        assertEquals(CoverageColumns.State.EMPTY, columns.cell(0, 0));
        assertEquals(CoverageColumns.State.EMPTY, columns.cell(1, 1));
        assertEquals(CoverageColumns.State.UNKNOWN, columns.cell(2, 1));
        assertThrows(IllegalArgumentException.class, () -> new CoverageColumns(1, 0, 0, 3, input));
        input[0] = 3;
        assertThrows(IllegalArgumentException.class, () -> new CoverageColumns(1, 0, 0, 1, input));
    }
}
