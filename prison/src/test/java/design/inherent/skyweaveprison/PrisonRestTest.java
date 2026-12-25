/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import net.minecraft.server.players.SleepStatus;
import net.minecraft.world.entity.player.Player.BedSleepingProblem;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PrisonRestTest {
    @Test void recheckOnlyTheUnmodifiedDimensionRefusal() {
        var here=BedSleepingProblem.NOT_POSSIBLE_HERE;
        assertTrue(PrisonRest.retryDimensionCheck(here,here));
        for(var reason:BedSleepingProblem.values()) {
            if(reason!=here) {
                assertFalse(PrisonRest.retryDimensionCheck(here,reason));
                assertFalse(PrisonRest.retryDimensionCheck(reason,here));
            }
        }
        assertFalse(PrisonRest.retryDimensionCheck(null,here));
        assertFalse(PrisonRest.retryDimensionCheck(here,null));
    }

    @Test void zeroVotesCannotSkipNightEvenAtZeroPercent() {
        var votes=new SleepStatus();
        for(int percentage:new int[]{0,1,50,100,101})
            assertFalse(votes.areEnoughSleeping(percentage));
    }
}
