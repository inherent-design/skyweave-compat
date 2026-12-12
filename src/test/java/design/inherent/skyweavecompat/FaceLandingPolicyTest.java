package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.client.FaceLandingPolicy;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FaceLandingPolicyTest {
    @Test void impactWithoutDamageKeepsLightLandingInsteadOfWinceOrPain() {
        // Creative immunity and cancelled/protected damage need no equipment-name prediction.
        assertEquals(1, FaceLandingPolicy.weight(2, false, 1_000_000));
        assertEquals(1, FaceLandingPolicy.weight(3, false, 1_000_000));
    }

    @Test void actualHurtAndItsNativeRecentWindowKeepSeverity() {
        for (int weight : new int[]{2, 3}) {
            assertEquals(weight, FaceLandingPolicy.weight(weight, true, 1_000_000));
            assertEquals(weight, FaceLandingPolicy.weight(weight, false, 0));
            assertEquals(weight, FaceLandingPolicy.weight(weight, false, 13.999f));
            assertEquals(1, FaceLandingPolicy.weight(weight, false, 14));
        }
    }

    @Test void onlyKnownHeavySignalsChangeAndInvalidHurtAgeIsNotDamage() {
        for (int weight : new int[]{-1, 0, 1, 4, Integer.MAX_VALUE})
            assertEquals(weight, FaceLandingPolicy.weight(weight, false, 1_000_000));
        for (float age : new float[]{-1, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY})
            assertEquals(1, FaceLandingPolicy.weight(3, false, age));
    }
}
