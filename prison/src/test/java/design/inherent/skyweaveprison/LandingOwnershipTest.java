package design.inherent.skyweaveprison;

import design.inherent.skyweaveprison.world.MainIslands;
import design.inherent.skyweaveprison.world.LandingColumns.Column;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LandingOwnershipTest {
    private final String profile="a".repeat(64);
    private final MainIslands.Main main=new MainIslands.Main(new MainIslands.Key(0,0,42),0,70,0,-32,0,-32,32,160,32);
    private final Column column=new Column(1,2);
    private MainIslands source(MainIslands.Surface surface) {return new MainIslands(512,0,(x,z)->main,surface);}

    @Test void anExactCandidateWaitsWithoutBlockingAndReusesOnlyItsCompletedResult() {
        var calls=new AtomicInteger();var tasks=new ArrayDeque<Runnable>();
        var provider=source((owner,x,z)->{assertEquals(main,owner);assertEquals(1,x);assertEquals(2,z);calls.incrementAndGet();return true;});
        var lookup=new LandingOwnership(provider,profile,main);
        assertEquals(LandingOwnership.Status.PENDING,lookup.poll(provider,profile,main,column,tasks::add));
        assertTrue(lookup.waitingFor(column));assertEquals("queued",lookup.stage());assertEquals(0,calls.get());
        assertEquals(LandingOwnership.Status.PENDING,lookup.poll(provider,profile,main,column,tasks::add));
        assertEquals(1,tasks.size());assertFalse(lookup.approved(provider,profile,main,column));
        tasks.removeFirst().run();
        assertEquals(LandingOwnership.Status.OWNED,lookup.poll(provider,profile,main,column,tasks::add));
        assertTrue(lookup.approved(provider,profile,main,column));assertEquals(1,calls.get());assertTrue(tasks.isEmpty());
        assertFalse(lookup.approved(provider,profile,main,new Column(2,2)));
        assertTrue(lookup.queryNanos()>=0);
    }

    @Test void falseOwnershipNeverAuthorizesAndTheNextColumnHasItsOwnBoundedJob() {
        var calls=new AtomicInteger();var tasks=new ArrayDeque<Runnable>();
        var provider=source((owner,x,z)->{calls.incrementAndGet();return x==2;});
        var lookup=new LandingOwnership(provider,profile,main);
        lookup.poll(provider,profile,main,column,tasks::add);tasks.removeFirst().run();
        assertEquals(LandingOwnership.Status.OTHER,lookup.poll(provider,profile,main,column,tasks::add));
        assertFalse(lookup.approved(provider,profile,main,column));
        var next=new Column(2,2);
        assertEquals(LandingOwnership.Status.PENDING,lookup.poll(provider,profile,main,next,tasks::add));
        assertEquals(1,tasks.size());tasks.removeFirst().run();
        assertEquals(LandingOwnership.Status.OWNED,lookup.poll(provider,profile,main,next,tasks::add));
        assertFalse(lookup.approved(provider,profile,main,column));assertEquals(2,calls.get());
    }

    @Test void equivalentButDifferentProviderProfileDescriptorAndColumnCannotBorrowApproval() {
        var provider=source((owner,x,z)->true);var lookup=new LandingOwnership(provider,profile,main);
        assertEquals(LandingOwnership.Status.OWNED,lookup.poll(provider,profile,main,column,Runnable::run));
        var other=new MainIslands(provider.spacing(),provider.halo(),provider.source(),provider.surface());
        assertFalse(lookup.approved(other,profile,main,column));
        assertFalse(lookup.approved(source((owner,x,z)->true),profile,main,column));
        assertFalse(lookup.approved(provider,"b".repeat(64),main,column));
        var changed=new MainIslands.Main(main.key(),0,71,0,-32,0,-32,32,160,32);
        assertFalse(lookup.approved(provider,profile,changed,column));
        assertThrows(IllegalStateException.class,()->lookup.poll(other,profile,main,column,Runnable::run));
        assertThrows(IllegalStateException.class,()->lookup.poll(provider,"b".repeat(64),main,column,Runnable::run));
        assertFalse(lookup.approved(provider,profile,main,new Column(1,3)));
    }

    @Test void aPendingColumnCannotBeReplacedByAnotherSubmission() {
        var tasks=new ArrayDeque<Runnable>();var provider=source((owner,x,z)->true);
        var lookup=new LandingOwnership(provider,profile,main);
        lookup.poll(provider,profile,main,column,tasks::add);
        assertThrows(IllegalStateException.class,()->lookup.poll(provider,profile,main,new Column(2,2),tasks::add));
        assertEquals(1,tasks.size());
    }

    @Test void providerFailuresAndRejectedSubmissionCannotBecomeApprovalOrImplicitRetries() {
        var cause=new IllegalArgumentException("metadata failed");var calls=new AtomicInteger();
        var provider=source((owner,x,z)->{calls.incrementAndGet();throw cause;});
        var lookup=new LandingOwnership(provider,profile,main);
        var failure=assertThrows(IllegalStateException.class,()->lookup.poll(provider,profile,main,column,Runnable::run));
        assertSame(cause,failure.getCause());assertFalse(lookup.approved(provider,profile,main,column));assertEquals(1,calls.get());
        assertThrows(IllegalStateException.class,()->lookup.poll(provider,profile,main,column,Runnable::run));
        assertEquals(1,calls.get());
        var rejectedProvider=source((owner,x,z)->true);
        var captured=new LandingOwnership(rejectedProvider,profile,main);
        assertThrows(RejectedExecutionException.class,()->captured.poll(rejectedProvider,profile,main,column,
                job->{throw new RejectedExecutionException("closed worker");}));
        assertFalse(captured.approved(rejectedProvider,profile,main,column));
    }

    @Test void cancellationBeforeExecutionPreventsTheCallAndFreesTheQueuedSlot() throws Exception {
        var calls=new AtomicInteger();var provider=source((owner,x,z)->{calls.incrementAndGet();return true;});
        var queue=new LinkedBlockingQueue<Runnable>();
        try(var worker=new ThreadPoolExecutor(0,1,1,TimeUnit.SECONDS,queue)) {
            // Keep a real worker occupied so the exact FutureTask stays queued.
            var entered=new CountDownLatch(1);var gate=new CountDownLatch(1);
            worker.execute(()->{entered.countDown();try{gate.await(2,TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}});
            assertTrue(entered.await(1,TimeUnit.SECONDS));
            var lookup=new LandingOwnership(provider,profile,main);
            lookup.poll(provider,profile,main,column,worker);
            assertEquals(1,queue.size());lookup.close();lookup.close();assertTrue(queue.isEmpty());
            assertFalse(lookup.approved(provider,profile,main,column));gate.countDown();
        }
        assertEquals(0,calls.get());
    }

    @Test void aLateRunningResultCannotReviveRetiredAuthorityAndNeverRunsOnTheCaller() throws Exception {
        var began=new CountDownLatch(1);var gate=new CountDownLatch(1);var thread=new AtomicReference<Thread>();
        var provider=source((owner,x,z)->{
            thread.set(Thread.currentThread());began.countDown();
            try{if(!gate.await(2,TimeUnit.SECONDS))throw new IllegalStateException("test gate expired");}
            catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}
            return true;
        });
        var lookup=new LandingOwnership(provider,profile,main);
        try(var worker=Executors.newSingleThreadExecutor()) {
            lookup.poll(provider,profile,main,column,worker);assertTrue(began.await(1,TimeUnit.SECONDS));
            assertNotSame(Thread.currentThread(),thread.get());lookup.close();gate.countDown();
        }
        assertFalse(lookup.approved(provider,profile,main,column));assertEquals("retired",lookup.stage());
        assertThrows(IllegalStateException.class,()->lookup.poll(provider,profile,main,column,Runnable::run));
    }

    @Test void cancellingARunningOwnerCannotSpendOrCancelTheQueuedPeersVerdict() throws Exception {
        var started=new CountDownLatch(1);var release=new CountDownLatch(1);var peerRan=new CountDownLatch(1);
        var order=new java.util.concurrent.CopyOnWriteArrayList<String>();
        var providerA=source((owner,x,z)->{
            order.add("A-start");started.countDown();
            try {if(!release.await(5,TimeUnit.SECONDS))throw new IllegalStateException("fixture gate expired");}
            catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}
            order.add("A-end");return true;
        });
        var providerB=source((owner,x,z)->{order.add("B");peerRan.countDown();return true;});
        var a=new LandingOwnership(providerA,profile,main);
        var b=new LandingOwnership(providerB,profile,main);
        try(var worker=Executors.newSingleThreadExecutor()) {
            try {
                a.poll(providerA,profile,main,column,worker);assertTrue(started.await(2,TimeUnit.SECONDS));
                assertEquals(LandingOwnership.Status.PENDING,b.poll(providerB,profile,main,column,worker));
                assertEquals("queued",b.stage());a.close();
                assertFalse(a.approved(providerA,profile,main,column));
                assertEquals("queued",b.stage());assertFalse(b.approved(providerB,profile,main,column));
            } finally {release.countDown();}
            assertTrue(peerRan.await(2,TimeUnit.SECONDS));
        }
        assertEquals(java.util.List.of("A-start","A-end","B"),order);
        assertEquals(LandingOwnership.Status.OWNED,b.poll(providerB,profile,main,column,Runnable::run));
        assertTrue(b.approved(providerB,profile,main,column));
        assertFalse(a.approved(providerA,profile,main,column));
        assertFalse(a.approved(providerB,profile,main,column));
        assertFalse(b.approved(providerA,profile,main,column));
    }
}
