package design.inherent.reflection.client;

import design.inherent.reflection.MirrorOptions.Resolution;
import design.inherent.reflection.MirrorOptions.Settings;
import design.inherent.reflection.Reflection.Visibility;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MirrorOptionsTest {
    @Test void localPreferencesCanOnlyRestrictVisibility() {
        for (var policy : Visibility.values()) {
            assertEquals(policy, new Settings(true,false,16,60,Resolution.HIGH,false).effective(policy));
            assertEquals(Visibility.SOLID, new Settings(false,false,8,30,Resolution.LOW,true).effective(policy));
            assertEquals(policy == Visibility.SOLID ? policy : Visibility.SCREEN,
                    new Settings(true,true,8,30,Resolution.ADAPTIVE,true).effective(policy));
        }
    }

    @Test void resolutionAndBackoffAreIndependent() {
        assertEquals(2, new Settings(true,false,8,30,Resolution.HIGH,true).quality(0));
        assertEquals(0, new Settings(true,false,8,30,Resolution.ADAPTIVE,false).quality(0));
        var budget = new FrameBudget();
        budget.begin(240);
        assertFalse(budget.acquire(true));
        assertTrue(budget.acquire(false));
        assertFalse(budget.acquire(false));
        budget.charge(40_000_000);
        assertTrue(budget.interval(true,60,true)>budget.interval(true,60,false));
        assertEquals(125_000_000L,budget.interval(false,60,false));
        assertEquals(1_000_000_000L,budget.interval(true,1,true));
    }
}
