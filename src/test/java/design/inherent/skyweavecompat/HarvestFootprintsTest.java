package design.inherent.skyweavecompat;

import static org.junit.jupiter.api.Assertions.*;
import design.inherent.skyweavecompat.harvest.HarvestFootprints;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class HarvestFootprintsTest {
    @Test void selectedShapesHaveExactCountsBoundsAndNoDuplicates() {
        var shapes = HarvestFootprints.Shape.values(); int[] counts = {1, 2, 5, 9, 13, 25};
        for (int i = 0; i < shapes.length; i++) for (var facing : Direction.Plane.HORIZONTAL) {
            var offsets = HarvestFootprints.offsets(shapes[i], facing);
            assertEquals(counts[i], offsets.size(), shapes[i].name());
            assertEquals(offsets.size(), new HashSet<>(offsets).size());
            assertEquals(BlockPos.ZERO, offsets.getFirst());
            assertTrue(offsets.stream().allMatch(pos -> pos.getY() == 0 && Math.abs(pos.getX()) <= 3 && Math.abs(pos.getZ()) <= 3));
            if (shapes[i] == HarvestFootprints.Shape.FORWARD) assertEquals(BlockPos.ZERO.relative(facing), offsets.get(1));
            if (shapes[i] == HarvestFootprints.Shape.DIAMOND_7)
                assertTrue(offsets.stream().allMatch(pos -> Math.abs(pos.getX()) + Math.abs(pos.getZ()) <= 3));
        }
    }
}
