/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import java.util.function.BooleanSupplier;

/** Right-click routing after the author and narrow navigation exceptions.
 * FALL_THROUGH only suppresses the two on-block paths. Minecraft decides
 * whether to try air use, continue to the next hand or stop. */
enum ProtectedUse {
    NATIVE, STATION, DRAW, FALL_THROUGH, DENY;

    // A drawable face on a cache does not give the held tool priority
    // over opening it. Ask the optional provider only on the item path.
    static ProtectedUse route(boolean nativeTarget,boolean authorizedStation,boolean sneaking,
                              boolean consumable,BooleanSupplier canDraw) {
        if (nativeTarget) return NATIVE;
        if (authorizedStation && !sneaking) return STATION;
        if (canDraw.getAsBoolean()) return DRAW;
        return consumable ? FALL_THROUGH : DENY;
    }

    static boolean consumable(boolean bucket,boolean food,boolean drink,boolean splash) {
        return !bucket && (food || drink || splash);
    }

    static boolean denyAirUse(boolean bucket,boolean blockItem,boolean consumable) {
        return bucket || blockItem && !consumable;
    }
}
