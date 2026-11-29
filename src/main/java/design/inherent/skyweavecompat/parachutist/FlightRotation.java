/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.parachutist;

/** Repair only last-bit error in the native normalized horizontal dot product. */
public final class FlightRotation {
    private static final double ROUND_OFF = 4 * Math.ulp(1.0);

    private FlightRotation() {}

    public static double cosine(double value) {
        if (value > 1.0 && value <= 1.0 + ROUND_OFF) return 1.0;
        if (value < -1.0 && value >= -1.0 - ROUND_OFF) return -1.0;
        return value;
    }
}
