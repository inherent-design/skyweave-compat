/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.parachutist;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FlightRotationTest {
    @Test void observedNativeRoundOffNoLongerPoisonsTheRotation() {
        double observed = 1.0000000000000002;
        assertTrue(Double.isNaN(Math.acos(observed)));
        assertEquals(0.0, Math.acos(FlightRotation.cosine(observed)));
        assertEquals(Math.PI, Math.acos(FlightRotation.cosine(-observed)));
    }

    @Test void validCosinesAndTheirOriginalAnglesAreBitIdentical() {
        for (int i = 0; i <= 10000; i++) {
            double value = -1 + i / 5000.0;
            assertEquals(Double.doubleToRawLongBits(value), Double.doubleToRawLongBits(FlightRotation.cosine(value)));
            assertEquals(Double.doubleToRawLongBits(Math.acos(value)), Double.doubleToRawLongBits(Math.acos(FlightRotation.cosine(value))));
        }
        assertEquals(Double.doubleToRawLongBits(-0.0), Double.doubleToRawLongBits(FlightRotation.cosine(-0.0)));
    }

    @Test void onlyTinyBoundaryErrorIsRepaired() {
        double value = 1;
        for (int step = 1; step <= 4; step++) {
            value = Math.nextUp(value);
            assertEquals(1, FlightRotation.cosine(value));
            assertEquals(-1, FlightRotation.cosine(-value));
        }
        for (double invalid : new double[]{Math.nextUp(value), -Math.nextUp(value), 2, -2,
                Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.longBitsToDouble(0x7ff8000000000042L)}) {
            assertEquals(Double.doubleToRawLongBits(invalid), Double.doubleToRawLongBits(FlightRotation.cosine(invalid)));
            assertTrue(Double.isNaN(Math.acos(FlightRotation.cosine(invalid))));
        }
    }
}
