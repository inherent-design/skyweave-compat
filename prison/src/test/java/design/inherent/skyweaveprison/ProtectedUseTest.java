/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import org.junit.jupiter.api.Test;
import static design.inherent.skyweaveprison.ProtectedUse.*;
import static org.junit.jupiter.api.Assertions.*;

class ProtectedUseTest {
    @Test void selectionIsLocalToTheHandBeingTried() {
        assertEquals(DENY,route(false,false,false,false,()->false)); // empty main hand
        assertEquals(FALL_THROUGH,route(false,false,false,true,()->false)); // edible offhand
        assertTrue(consumable(false,true,false,false));
        assertTrue(consumable(false,false,true,false));
        assertTrue(consumable(false,false,false,true));
        assertFalse(consumable(false,false,false,false)); // no blanket throwable permission
    }

    @Test void graveAndNodeKeepNativePriorityAndStandingStationClaimsTheClick() {
        for (boolean food:new boolean[]{true,false}) {
            for (boolean shift:new boolean[]{true,false})
                assertEquals(NATIVE,route(true,false,shift,food,()->false));
            assertEquals(STATION,route(false,true,false,food,()->false));
            assertEquals(food ? FALL_THROUGH : DENY,route(false,true,true,food,()->false));
            assertEquals(food ? FALL_THROUGH : DENY,route(false,false,false,food,()->false));
        }
    }

    @Test void standingStorageAndNativeTargetsNeverConsultTheDrawingProvider() {
        for (int bits=0;bits<32;bits++) {
            boolean nativeTarget=(bits&1)!=0, station=(bits&2)!=0, sneaking=(bits&4)!=0;
            boolean food=(bits&8)!=0, drawable=(bits&16)!=0;
            var calls=new java.util.concurrent.atomic.AtomicInteger();
            var selected=route(nativeTarget,station,sneaking,food,()->{
                calls.incrementAndGet();
                return drawable;
            });
            if (nativeTarget || station && !sneaking) {
                assertEquals(nativeTarget ? NATIVE : STATION,selected);
                assertEquals(0,calls.get());
            } else {
                assertEquals(drawable ? DRAW : food ? FALL_THROUGH : DENY,selected);
                assertEquals(1,calls.get());
            }
        }
    }

    @Test void foodComponentsCannotEnableBucketUseOrCropPlacement() {
        assertFalse(consumable(true,true,false,false));
        assertTrue(denyAirUse(true,false,true));
        assertTrue(denyAirUse(false,true,false));
        assertFalse(denyAirUse(false,true,true));
        assertEquals(FALL_THROUGH,route(false,false,false,consumable(false,true,false,false),()->false));
        assertFalse(denyAirUse(false,false,false)); // unrelated native item actions
    }
}
