package design.inherent.skyweavecompat.dh;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class InitializationAdmissionTest {
    @Test void failedAttemptsCanRetryForeverWithoutSleepingOrBlockingOtherWrappers() {
        var first = new InitializationAdmission(); var other = new InitializationAdmission();
        long now = Long.MAX_VALUE - 500_000_000L;
        for (int i = 0; i < 10; i++) {
            assertTrue(first.begin(now)); assertFalse(first.begin(now));
            first.failed(now); first.finish();
            assertFalse(first.begin(now + 999_999_999L));
            assertTrue(other.begin(now)); other.finish();
            now += 1_000_000_000L;
        }
        assertTrue(first.begin(now)); first.finish(); // Successful recovery removes the failed delay.
        assertTrue(first.begin(now)); first.finish();
    }
}
