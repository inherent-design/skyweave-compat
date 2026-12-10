package design.inherent.skyweavecompat.rendering;

import com.seibel.distanthorizons.core.enums.EDhDirection;
import com.seibel.distanthorizons.core.sql.dto.util.FullDataMinMaxPosUtil;
import java.util.HashSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CoverageWindowTest {
    @Test void nativeFullSectionAndFourNeighborStripsNeverAliasOrReadOutsideStorage() {
        for (EDhDirection direction : new EDhDirection[]{null, EDhDirection.NORTH, EDhDirection.SOUTH, EDhDirection.EAST, EDhDirection.WEST}) {
            long encoded = direction == null ? FullDataMinMaxPosUtil.encodeAdjMinMaxPos((short)0, (short)64, (short)0, (short)64)
                    : FullDataMinMaxPosUtil.getEncodedMinMaxPos(direction);
            var window = new CoverageWindow(FullDataMinMaxPosUtil.getAdjMinX(encoded), FullDataMinMaxPosUtil.getAdjMaxX(encoded),
                    FullDataMinMaxPosUtil.getAdjMinZ(encoded), FullDataMinMaxPosUtil.getAdjMaxZ(encoded));
            int count = direction == null ? 4096 : 64;
            var seen = new HashSet<Integer>();
            byte[] observed = new byte[4096];
            for (int x = 0; x < 64; x++) for (int z = 0; z < 64; z++) {
                final int px = x, pz = z;
                if (x < window.minX() || x >= window.maxX() || z < window.minZ() || z >= window.maxZ()) {
                    assertThrows(IndexOutOfBoundsException.class, () -> window.index(px, pz));
                } else {
                    int index = window.index(x, z);
                    assertTrue(index >= 0 && index < count);
                    assertTrue(seen.add(index), "distinct source columns must not alias");
                    observed[x * 64 + z] = (byte) CoverageColumns.State.EMPTY.ordinal();
                }
            }
            assertEquals(count, seen.size());
            var columns = new CoverageColumns(1, 0, 0, 1, observed);
            for (int x = 0; x < 4; x++) for (int z = 0; z < 4; z++)
                assertEquals(direction == null ? CoverageColumns.State.EMPTY : CoverageColumns.State.UNKNOWN, columns.cell(x, z),
                        "one observed border cannot certify a complete cell as empty");
        }
        assertEquals(10, new CoverageWindow(0, 64, 63, 64).index(10, 63));
        assertEquals(4095, new CoverageWindow(0, 64, 0, 64).index(63, 63));
        assertThrows(IllegalArgumentException.class, () -> new CoverageWindow(0, 65, 0, 64));
        assertThrows(IllegalArgumentException.class, () -> new CoverageWindow(0, 64, 3, 3));
    }
}
