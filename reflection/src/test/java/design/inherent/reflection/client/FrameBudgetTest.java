package design.inherent.reflection.client;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class FrameBudgetTest {
    @Test void boundedCreditAccountsForCaptureAndSharesOneGrant() {
        var budget=new FrameBudget();
        assertFalse(budget.acquire());
        budget.begin(60);
        assertTrue(budget.acquire());
        budget.charge(12_000_000);
        assertFalse(budget.acquire());
        budget.finish(23_000_000);
        budget.begin(60);
        assertFalse(budget.acquire());
        for(int i=0;i<10;i++) { budget.finish(11_000_000); budget.begin(60); }
        assertTrue(budget.acquire());
        assertTrue(budget.interval(true)<budget.interval(false));
    }

    @Test void pressureDropsResolutionAndHealthyFramesRestoreIt() {
        var budget=new FrameBudget();
        for(int i=0;i<24;i++) { budget.begin(60); budget.finish(30_000_000); }
        assertEquals(0,budget.quality());
        for(int i=0;i<200;i++) { budget.begin(60); budget.finish(4_000_000); }
        assertEquals(2,budget.quality());
    }

    @Test void gpuAndFpsCapAffectAdmissionWithoutPermanentStarvation() {
        var slow=new FrameBudget();
        var fast=new FrameBudget();
        slow.begin(30);
        fast.begin(144);
        assertTrue(slow.acquire());
        assertTrue(fast.acquire());
        fast.gpuSample(55_000_000);
        assertEquals(110_000_000,fast.interval(true));
        fast.charge(1_000_000);
        fast.finish(9_000_000);
        fast.begin(144);
        assertFalse(fast.acquire());
        for(int i=0;i<400;i++) { fast.finish(10_000_000); fast.begin(144); }
        assertTrue(fast.acquire());
    }
}
