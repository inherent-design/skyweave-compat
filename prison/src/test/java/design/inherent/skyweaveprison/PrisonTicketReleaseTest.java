package design.inherent.skyweaveprison;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PrisonTicketReleaseTest {
    @Test void successfulAndEmptyReleaseAttemptOnlyTheirOwnTicketsOnce() {
        var keys=List.of(0,1,2,3);var attempted=new ArrayList<Integer>();
        assertDoesNotThrow(()->PrisonTicketRelease.run(keys,attempted::add));assertEquals(keys,attempted);
        PrisonTicketRelease.run(List.of(),key->fail("No owned ticket exists"));
    }
    @Test void runtimeFailureCannotPreventLaterIndependentReleaseAttemptsOrHideOtherCauses() {
        var attempted=new ArrayList<Integer>();var first=new IllegalStateException("first release");var second=new IllegalArgumentException("second release");
        var earlier=new IllegalStateException("existing context");first.addSuppressed(earlier);
        assertSame(first,assertThrows(IllegalStateException.class,()->PrisonTicketRelease.run(List.of(0,1,2,3),key->{
            attempted.add(key);if(key==1)throw first;if(key==3)throw second;
        })));
        assertEquals(List.of(0,1,2,3),attempted);assertArrayEquals(new Throwable[]{earlier,second},first.getSuppressed());
    }
    @Test void aReusedExceptionObjectDoesNotCauseSelfSuppressionOrAnImplicitRetry() {
        var attempted=new ArrayList<Integer>();var failure=new IllegalStateException("same backend failure");
        assertSame(failure,assertThrows(IllegalStateException.class,()->PrisonTicketRelease.run(List.of(0,1,2,3),key->{attempted.add(key);throw failure;})));
        assertEquals(List.of(0,1,2,3),attempted);assertEquals(0,failure.getSuppressed().length);
    }
    @Test void callbackMutationCannotTruncateTheOriginalOwnedSnapshot() {
        var owned=new LinkedHashSet<>(List.of(0,1,2,3));var attempted=new ArrayList<Integer>();
        PrisonTicketRelease.run(owned,key->{attempted.add(key);owned.clear();});assertEquals(List.of(0,1,2,3),attempted);
    }
    @Test void fatalErrorsRemainFatalWithoutBecomingAnOrdinaryCleanupOutcome() {
        var attempted=new ArrayList<Integer>();var failure=new LinkageError("native release linkage");
        assertSame(failure,assertThrows(LinkageError.class,()->PrisonTicketRelease.run(List.of(0,1,2,3),key->{attempted.add(key);if(key==1)throw failure;})));
        assertEquals(List.of(0,1),attempted);
    }
    @Test void retirementAttemptsEveryTripAndLoaderShutdownWhilePreservingAllRuntimeCauses() {
        var attempted=new ArrayList<Integer>();var finishes=new java.util.concurrent.atomic.AtomicInteger();
        var first=new IllegalStateException("trip release");var second=new IllegalArgumentException("another trip release");var last=new IllegalStateException("loader shutdown");
        assertSame(first,assertThrows(IllegalStateException.class,()->PrisonTicketRelease.runAllThen(List.of(0,1,2),key->{
            attempted.add(key);if(key==0)throw first;if(key==2)throw second;
        },()->{finishes.incrementAndGet();throw last;})));
        assertEquals(List.of(0,1,2),attempted);assertEquals(1,finishes.get());assertArrayEquals(new Throwable[]{second,last},first.getSuppressed());
    }
    @Test void successfulRetirementFinalizesOnceIncludingAnEmptyReleaseGroup() {
        var finishes=new java.util.concurrent.atomic.AtomicInteger();var released=new ArrayList<Integer>();
        PrisonTicketRelease.runAllThen(List.of(0,1),released::add,finishes::incrementAndGet);
        PrisonTicketRelease.runAllThen(List.<Integer>of(),released::add,finishes::incrementAndGet);
        assertEquals(List.of(0,1),released);assertEquals(2,finishes.get());
    }

}
