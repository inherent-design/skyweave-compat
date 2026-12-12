package design.inherent.skyweavecompat.rendering;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DiegesisEmfClockTest {
    @Test void originalUnsetTimestampPreventsFirstScanAndCorrectionMakesNativeGuardRun() {
        for (long now : new long[]{0, 1, 5001, 1_000_000, Long.MAX_VALUE}) {
            assertFalse(now - Long.MIN_VALUE > 5000L, "original first scan, now=" + now);
            assertTrue(now - DiegesisEmfClock.checkedAt(Long.MIN_VALUE, now) > 5000L);
        }
    }

    @Test void nativeTimestampWriterRetainsFiveSecondCadenceAndResourceWithdrawal() {
        long checkedAt = 10_000L;
        for (long elapsed : new long[]{0, 4999, 5000, 5001}) {
            long now = checkedAt + elapsed;
            assertEquals(checkedAt, DiegesisEmfClock.checkedAt(checkedAt, now));
            assertEquals(elapsed > 5000L, now - DiegesisEmfClock.checkedAt(checkedAt, now) > 5000L);
        }
        long beforeWrap = Long.MAX_VALUE - 100L;
        long afterWrap = beforeWrap + 5001L;
        assertTrue(afterWrap - DiegesisEmfClock.checkedAt(beforeWrap, afterWrap) > 5000L);
    }
}
