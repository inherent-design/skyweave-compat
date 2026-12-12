package design.inherent.skyweavecompat.fishing;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FishSizeRankTest {
    @Test void ordinaryBandAndGiantTailShareOneContinuousSpeciesScaleWithoutRepricingNativeGrades() {
        double previous = -1;
        for (int i = 0; i <= 1000; i++) {
            double quantile = i / 1000.;
            double score = FishSizeRank.project(quantile, false, 1 + quantile, 2, .95);
            assertTrue(score > previous && score <= .95);
            assertEquals((float) ((1 - quantile) * 100), FishSizeRank.nativeGrade(score, .95), 0.00001);
            previous = score;
        }
        assertEquals(.95, FishSizeRank.project(1, true, 20, 20, .95));
        assertEquals(.975, FishSizeRank.project(1, true, 40, 20, .95));
        assertEquals(.9875, FishSizeRank.project(1, true, 80, 20, .95));
        assertEquals(0, FishSizeRank.nativeGrade(.9875, .95));
        assertTrue(FishSizeRank.project(1, true, 800, 20, .95) < 1);
    }
    @Test void savedBandSurvivesGoldenAndNbtWithoutReinterpretingEarlierOrdinaryRankData() {
        var old = new FishSpecimen(UUID.randomUUID(), "tide:bluegill", "length-first-e1", "0".repeat(64),
                19, 100, .4, 3, 2, 60, false, "COMMON", false, "hof-hook");
        assertFalse(FishSpecimens.encode(old).contains("giantStartRank"));
        assertEquals(old, FishSpecimens.read(FishSpecimens.encode(old)).orElseThrow());
        var giant = new FishSpecimen(UUID.randomUUID(), "tide:bluegill", "length-first-e2", "0".repeat(64),
                40, 800, .975, 3, 2, 0, true, "COMMON", false, "hof-hook", .95);
        assertEquals(.95, giant.golden(true).giantStartRank());
        assertEquals(giant, FishSpecimens.read(FishSpecimens.encode(giant)).orElseThrow());
        var invalid = FishSpecimens.encode(giant); invalid.putDouble("referenceRank", .5);
        assertTrue(FishSpecimens.read(invalid).isEmpty());
        for (double boundary : new double[]{0, -1, 2, Double.NaN})
            assertThrows(IllegalArgumentException.class, () -> FishSizeRank.project(.5, false, 10, 20, boundary));
    }
}
