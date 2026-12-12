package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.sable.TransferRetirement;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TransferRetirementTest {
    @Test void copiedZeroMassTailIsClearedBeforeNativeDestructionAndRemoval() {
        var body = new Object(); var order = new ArrayList<String>();
        TransferRetirement.transfer(() -> {
            order.add("copy all destinations");
            assertTrue(TransferRetirement.destruction(body, () -> true, () -> order.add("native destroy leftovers")));
            assertTrue(TransferRetirement.removal(body, () -> true, () -> order.add("native retire")));
            assertTrue(TransferRetirement.destruction(body, () -> true, () -> fail("Duplicate destruction")));
            assertTrue(TransferRetirement.removal(body, () -> true, () -> fail("Duplicate removal")));
            order.add("clear remaining source lever");
        });
        assertEquals(List.of("copy all destinations", "clear remaining source lever", "native destroy leftovers", "native retire"), order);
    }

    @Test void transientInvalidMassDoesNotDestroyAValidCompletedBody() {
        var body = new Object(); boolean[] invalid = {true};
        TransferRetirement.transfer(() -> {
            assertTrue(TransferRetirement.destruction(body, () -> invalid[0], () -> fail("Completed positive-mass body destroyed")));
            assertTrue(TransferRetirement.removal(body, () -> invalid[0], () -> fail("Completed body retired")));
            invalid[0] = false;
        });
    }

    @Test void ordinaryInvalidBodiesOutsideTransferRemainNative() {
        var body = new Object();
        assertFalse(TransferRetirement.destruction(body, () -> true, () -> fail("Queued outside scope")));
        assertFalse(TransferRetirement.removal(body, () -> true, () -> fail("Queued outside scope")));
    }

    @Test void nestedTransfersFlushOnceAtOutermostReturnInNativeBodyOrder() {
        var first = new Object(); var second = new Object(); var order = new ArrayList<String>();
        TransferRetirement.transfer(() -> {
            TransferRetirement.destruction(first, () -> true, () -> order.add("first"));
            TransferRetirement.transfer(() -> {
                TransferRetirement.destruction(second, () -> true, () -> order.add("second"));
                TransferRetirement.removal(first, () -> true, () -> order.add("retire first"));
            });
            assertTrue(order.isEmpty());
        });
        assertEquals(List.of("first", "retire first", "second"), order);
    }

    @Test void cleanupFailuresRetainPrimaryAndDoNotLeakContextOrAbandonOtherBodies() {
        var primary = new IllegalArgumentException("native transfer failed");
        var cleanup = new IllegalStateException("native cleanup failed"); var order = new ArrayList<String>();
        var actual = assertThrows(IllegalArgumentException.class, () -> TransferRetirement.transfer(() -> {
            TransferRetirement.destruction(new Object(), () -> true, () -> { throw cleanup; });
            TransferRetirement.destruction(new Object(), () -> true, () -> order.add("other native cleanup"));
            throw primary;
        }));
        assertSame(primary, actual); assertArrayEquals(new Throwable[]{cleanup}, actual.getSuppressed());
        assertEquals(List.of("other native cleanup"), order);
        assertFalse(TransferRetirement.removal(new Object(), () -> true, () -> fail("Leaked scope")));
    }

    @Test void nativeCleanupRunsOutsideCompletedScopeAndInvalidBodiesStillRetire() {
        var body = new Object(); int[] count = {0};
        TransferRetirement.transfer(() -> {
            TransferRetirement.destruction(body, () -> true, () -> {
                count[0]++;
                assertFalse(TransferRetirement.destruction(body, () -> true, () -> fail("Recursive deferral")));
            });
            TransferRetirement.removal(body, () -> true, () -> count[0]++);
        });
        assertEquals(2, count[0]);
    }
}
