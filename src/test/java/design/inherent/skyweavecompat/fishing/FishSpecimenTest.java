package design.inherent.skyweavecompat.fishing;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FishSpecimenTest {
    @Test void boundedModelRetainsOrderedQuantilesAndInvertibleInteriorWithoutTailEscape() {
        var model = new FishLengthModel(3, 4.5, 1.5, 10);
        assertEquals(1.5, model.length(0));
        assertEquals(10, model.length(1));
        double previous = 0;
        for (int i = 1; i < 1000; i++) {
            double rank = i / 1000.;
            double length = model.length(rank);
            assertTrue(length > previous && length >= 1.5 && length <= 10);
            assertEquals(rank, model.rank(length), 1e-8);
            previous = length;
        }
        assertEquals(0, model.rank(.1));
        assertEquals(1, model.rank(100));
    }

    @Test void typicalAnchorsFitUntruncatedTideDistributionAndRejectInvalidDomains() {
        var model = new FishLengthModel(65, 115, .0001, 100000);
        assertEquals(65, model.length(.1), .0001);
        assertEquals(115, model.length(.9), .0001);
        for (double invalid : new double[]{-1, Double.NaN, Double.POSITIVE_INFINITY, 1.01})
            assertThrows(IllegalArgumentException.class, () -> model.length(invalid));
        assertThrows(IllegalArgumentException.class, () -> new FishLengthModel(4, 3, 1, 10));
        assertThrows(IllegalArgumentException.class, () -> new FishLengthModel(3, 4, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> new FishLengthModel(3, 4, 1, 3));
        var fixed = new FishLengthModel(4, 4, 4, 4);
        assertEquals(4, fixed.length(.8));
        assertEquals(4, fixed.length(0)); assertEquals(4, fixed.length(1));
        assertEquals(.5, fixed.rank(4));
        assertEquals(0, fixed.rank(3));
        assertThrows(IllegalArgumentException.class, () -> new FishLengthModel(4, 4, 2, 6));
    }

    @Test void massAndGoldenNeverRecalibrateChallengeOrFabricatePerfectPerformance() {
        var id = UUID.randomUUID();
        var fish = new FishSpecimen(id, "tide:bedrock_bug", "length-v1", "0".repeat(64), 3.75, .5,
                .6, 900, 6, 40, true, "RARE", false, "hof-hook");
        var golden = fish.golden(true);
        assertEquals(id, golden.id());
        assertEquals(fish.lengthCm(), golden.lengthCm());
        assertEquals(fish.massGrams(), golden.massGrams());
        assertEquals(900, golden.challengeWeight());
        assertEquals(6, golden.challengePower());
        assertEquals(40, golden.rewardGrade());
        assertTrue(golden.giant() && golden.golden());
        assertEquals(.5 / 453.59237, fish.pounds());
        assertThrows(IllegalArgumentException.class, () -> new FishSpecimen(id, "bad", "m", "0".repeat(64), 1, 1, .5, 1, 1, 50, false, "COMMON", false, "hook"));
    }

    @Test void consistentDisplayRetainsContestPrecisionAndTinyPositiveMass() {
        assertEquals("12.35", FishMeasurementFormat.number(12.345));
        assertEquals("100.00", FishMeasurementFormat.number(100));
        assertEquals("0.00110", FishMeasurementFormat.number(.0011023));
        assertEquals("0.00", FishMeasurementFormat.number(0));
        assertThrows(IllegalArgumentException.class, () -> FishMeasurementFormat.number(Double.NaN));
    }

    @Test void savedSnapshotRoundTripsExactValuesAndRefusesUnknownOrMalformedData() {
        var fish = new FishSpecimen(UUID.randomUUID(), "tide:bluegill", "length-first-e1", "0".repeat(64), 17.123456789, 42.123456789,
                .123456789, 4.2, 2, 87.65432f, false, "COMMON", true, "hof-hook");
        var tag = FishSpecimens.encode(fish);
        assertEquals(fish, FishSpecimens.read(tag).orElseThrow());
        var future = tag.copy(); future.putInt("schema", 999);
        assertTrue(FishSpecimens.read(future).isEmpty());
        var malformed = tag.copy(); malformed.putDouble("massGrams", Double.NaN);
        assertTrue(FishSpecimens.read(malformed).isEmpty());
        var fractional = tag.copy(); fractional.putDouble("challengePower", 2.5);
        assertTrue(FishSpecimens.read(fractional).isEmpty());
        var missing = tag.copy(); missing.remove("referenceRank");
        assertTrue(FishSpecimens.read(missing).isEmpty());
        assertEquals(999, future.getInt("schema"), "Reading cannot rewrite an unknown saved schema");
    }
}
