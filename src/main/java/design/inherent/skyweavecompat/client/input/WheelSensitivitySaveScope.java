/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client.input;

/** Only the exact wheel option captured from the saving Options owner may expose its stored value. */
public final class WheelSensitivitySaveScope {
    private static final ThreadLocal<Object> WHEEL = new ThreadLocal<>();

    private WheelSensitivitySaveScope() {}

    public static void save(Object wheel, Runnable original) {
        java.util.Objects.requireNonNull(wheel);
        var previous = WHEEL.get();
        WHEEL.set(wheel);
        try {
            original.run();
        } finally {
            if (previous == null) WHEEL.remove();
            else WHEEL.set(previous);
        }
    }

    public static boolean active(Object option) {
        // A null value holds no option owner; ordinary reads need not recreate the entry repeatedly.
        return option != null && WHEEL.get() == option;
    }

    public static <T> T value(Object option, T stored, T publicValue) {
        return active(option) ? stored : publicValue;
    }
}
