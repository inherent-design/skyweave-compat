package design.inherent.skyweavecompat.terrain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

final class MiningLevelsTest {
    @Test void deepExpansionChangesGoldWithoutMovingIronOrTheBottom() {
        var frame = new GeologicalFrame(-34, 247);
        assertEquals(new MiningLevels(1, 22, 71, 141), MiningLevels.forFrame(frame, OreBand.REFERENCE));
        assertEquals(new MiningLevels(1, 22, 81, 141),
                MiningLevels.forFrame(frame, new OreBand(10, 16, 64, 0, 0, 3, 8)));
    }

    @Test void recommendationsFollowTheAnchor() {
        assertEquals(new MiningLevels(116, 125, 148, 180),
                MiningLevels.forFrame(new GeologicalFrame(100, 229), OreBand.REFERENCE));
    }
}
