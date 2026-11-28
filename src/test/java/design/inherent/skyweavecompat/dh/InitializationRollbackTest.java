package design.inherent.skyweavecompat.dh;

import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class InitializationRollbackTest {
    @Test void failureWithdrawsBeforeReverseReleaseAndPreservesTheOriginalError() {
        var events = new ArrayList<String>(); var primary = new Exception("native failure");
        var cleanup = new Exception("cleanup failure");
        var actual = assertThrows(Throwable.class, () -> InitializationRollback.initialize(() -> {
            InitializationRollback.releaseOnFailure(failure -> {
                events.add("first resource");
                InitializationRollback.releaseOnFailure(unrelated -> fail("Cleanup reused a failed initialization scope"));
            });
            InitializationRollback.releaseLastOnFailure(failure -> events.add("storage"));
            InitializationRollback.withdrawOnFailure(failure -> events.add("binding"));
            InitializationRollback.releaseOnFailure(failure -> { events.add("second resource"); throw cleanup; });
            InitializationRollback.withdrawOnFailure(failure -> events.add("network"));
            throw primary;
        }));
        assertSame(primary, actual); assertArrayEquals(new Throwable[]{cleanup}, primary.getSuppressed());
        assertEquals(java.util.List.of("binding", "network", "second resource", "first resource", "storage"), events);
        InitializationRollback.releaseOnFailure(failure -> fail("Completed scope leaked onto its thread"));
    }

    @Test void nestedFailureDoesNotRetireSuccessfulParentOrLaterInitialization() throws Throwable {
        var events = new ArrayList<String>(); var expected = new Exception("inner");
        Object result = new Object();
        assertSame(result, InitializationRollback.initialize(() -> {
            InitializationRollback.releaseOnFailure(failure -> events.add("parent"));
            assertSame(expected, assertThrows(Throwable.class, () -> InitializationRollback.initialize(() -> {
                InitializationRollback.releaseOnFailure(failure -> events.add("inner")); throw expected;
            })));
            return result;
        }));
        assertEquals(java.util.List.of("inner"), events);
        assertSame(result, InitializationRollback.initialize(() -> result));
        assertEquals(java.util.List.of("inner"), events);
    }
}
