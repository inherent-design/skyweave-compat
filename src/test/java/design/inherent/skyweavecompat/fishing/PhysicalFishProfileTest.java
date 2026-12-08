package design.inherent.skyweavecompat.fishing;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PhysicalFishProfileTest {
    @Test void pairedAuthoredProfileKeepsItsInverseNativeGradeAndCoherentAnchors() {
        var profile = new PhysicalFishProfile(PhysicalFishProfile.Mode.PAIRED, 80, 12000, 40, 7000, 3);
        assertEquals(new PhysicalFishProfile.Estimate(40, 5000), profile.estimate(0, 100, 1));
        assertEquals(new PhysicalFishProfile.Estimate(80, 12000), profile.estimate(0, 50, 1));
        assertEquals(new PhysicalFishProfile.Estimate(120, 19000), profile.estimate(0, 0, 1));
        var smaller = profile.estimate(0, 75, 1);
        var larger = profile.estimate(0, 25, 1);
        assertTrue(smaller.sizeCm() < larger.sizeCm() && smaller.massGrams() < larger.massGrams());
    }

    @Test void calibratedMassUsesTheActualNativeSizeWithoutRerollingOrPoundRounding() {
        var profile = new PhysicalFishProfile(PhysicalFishProfile.Mode.POWER, 3.75, .5, 0, 0, 3);
        var low = profile.estimate(3, 100, 1);
        var high = profile.estimate(4.5, 0, 1);
        assertEquals(3, low.sizeCm());
        assertEquals(.256, low.massGrams(), 1e-12);
        assertEquals(.864, high.massGrams(), 1e-12);
        assertTrue(low.massGrams() > 0 && high.massGrams() < 1);
        assertEquals(profile.estimate(3, 0, 1), low, "Physical mass must not consume or depend on reward grade");
    }

    @Test void intentionalMasslessSpeciesRemainMasslessIncludingGiants() {
        var profile = new PhysicalFishProfile(PhysicalFishProfile.Mode.MASSLESS, 920, 0, 120, 0, 3);
        assertEquals(new PhysicalFishProfile.Estimate(920, 0), profile.estimate(0, 50, 1));
        assertEquals(new PhysicalFishProfile.Estimate(3120, 0), profile.estimate(0, 0, 3));
    }

    @Test void giantsExtendPhysicalSizeAndMassWithoutClippingToOrdinaryAnchors() {
        var profile = new PhysicalFishProfile(PhysicalFishProfile.Mode.POWER, 100, 1000, 0, 0, 3);
        assertEquals(new PhysicalFishProfile.Estimate(300, 27000), profile.estimate(100, 0, 3));
        var paired = new PhysicalFishProfile(PhysicalFishProfile.Mode.PAIRED, 100, 1000, 20, 200, 3);
        assertEquals(new PhysicalFishProfile.Estimate(360, 32400), paired.estimate(0, 0, 3));
    }

    @Test void invalidCalibrationAndUnrepresentableResultsCannotSilentlyBecomeMeasurements() {
        assertThrows(IllegalArgumentException.class, () -> new PhysicalFishProfile(PhysicalFishProfile.Mode.POWER, 0, 1, 0, 0, 3));
        assertThrows(IllegalArgumentException.class, () -> new PhysicalFishProfile(PhysicalFishProfile.Mode.PAIRED, 1, 1, 2, 0, 3));
        assertThrows(IllegalArgumentException.class, () -> new PhysicalFishProfile(PhysicalFishProfile.Mode.MASSLESS, 1, 1, 0, 0, 3));
        var profile = new PhysicalFishProfile(PhysicalFishProfile.Mode.POWER, 1, 1, 0, 0, 3);
        assertThrows(IllegalArgumentException.class, () -> profile.estimate(1, Double.NaN, 1));
        assertThrows(IllegalArgumentException.class, () -> profile.estimate(0, 50, 1));
        assertThrows(IllegalArgumentException.class, () -> profile.estimate(1, 50, .5));
        assertThrows(IllegalArgumentException.class, () -> profile.estimate(Double.MAX_VALUE, 50, 1));
    }
}
