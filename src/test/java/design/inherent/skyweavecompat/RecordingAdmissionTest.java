package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.client.flashback.RecordingAdmission;
import design.inherent.skyweavecompat.client.flashback.RecordingAdmission.Reason;
import design.inherent.skyweavecompat.client.flashback.RecordingAdmission.Refused;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import static org.junit.jupiter.api.Assertions.*;

@Timeout(10)
class RecordingAdmissionTest {
    private static final long SECOND=TimeUnit.SECONDS.toNanos(1);
    private static RecordingAdmission<String> admission(ArrayBlockingQueue<String> queue) {
        return new RecordingAdmission<>(queue,()->false,()->null);
    }
    @Test void onlyTypedNormalCloseRefusalsCanBeIgnoredByAClosedRecorder() {
        var queue=new ArrayBlockingQueue<String>(1);var admission=admission(queue);
        admission.close();
        var closed=assertThrows(Refused.class,()->admission.submit("late",0));
        assertEquals(Reason.CLOSED,closed.reason());
        assertTrue(RecordingAdmission.isNormalCloseRefusal(true,closed));
        assertFalse(RecordingAdmission.isNormalCloseRefusal(false,closed));
        admission.stopped();
        var stopped=assertThrows(Refused.class,()->admission.submit("late",0));
        assertEquals(Reason.STOPPED,stopped.reason());
        assertTrue(RecordingAdmission.isNormalCloseRefusal(true,stopped));
        assertFalse(RecordingAdmission.isNormalCloseRefusal(false,stopped));
        assertFalse(RecordingAdmission.isNormalCloseRefusal(true,new IllegalStateException("Recording admission is closed")));
        assertTrue(queue.isEmpty());
    }
    @Test void normalClosureDoesNotHideWorkerFailureOrCapacityOrInterruption() {
        var queue=new ArrayBlockingQueue<String>(1);queue.add("kept");var admission=admission(queue);
        var full=assertThrows(Refused.class,()->admission.submit("new",0));
        assertEquals(Reason.FULL,full.reason());assertFalse(RecordingAdmission.isNormalCloseRefusal(true,full));
        admission.close();admission.stopped();var cause=new IllegalArgumentException("worker codec");admission.failed(cause);
        var failed=assertThrows(Refused.class,()->admission.submit("late",0));
        assertEquals(Reason.FAILED,failed.reason());assertSame(cause,failed.getCause());
        assertFalse(RecordingAdmission.isNormalCloseRefusal(true,failed));
        Thread.currentThread().interrupt();
        try {
            var interrupted=assertThrows(Refused.class,()->admission.submit("late",0));
            assertEquals(Reason.INTERRUPTED,interrupted.reason());assertTrue(Thread.currentThread().isInterrupted());
            assertFalse(RecordingAdmission.isNormalCloseRefusal(true,interrupted));
        } finally {Thread.interrupted();}
        assertEquals("kept",queue.peek());assertEquals(1,queue.size());
    }
    @Test void immediateAdmissionKeepsTheActualQueueAndOrder() {
        var queue=new ArrayBlockingQueue<String>(2);queue.add("existing");var admission=admission(queue);
        admission.submit("new",0);
        assertEquals("existing",queue.poll());assertEquals("new",queue.poll());assertTrue(queue.isEmpty());
    }
    @Test void capacityWaitExpiresExplicitlyWithoutInsertingOrDiscardingTasks() {
        var queue=new ArrayBlockingQueue<String>(1);queue.add("existing");var admission=admission(queue);
        long start=System.nanoTime();var failure=assertThrows(Refused.class,()->admission.submit("new",TimeUnit.MILLISECONDS.toNanos(20)));
        assertEquals(Reason.FULL,failure.reason());assertTrue(System.nanoTime()-start>=TimeUnit.MILLISECONDS.toNanos(20));
        assertEquals(1,queue.size());assertEquals("existing",queue.peek());
    }
    @Test void workerTakingATaskWakesAWaitingProducer() throws Exception {
        var queue=new ArrayBlockingQueue<String>(1);queue.add("existing");var admission=admission(queue);
        var failure=new AtomicReference<Throwable>();var entered=new CountDownLatch(1);
        var producer=new Thread(()->{entered.countDown();try{admission.submit("new",SECOND);}catch(Throwable error){failure.set(error);}});
        producer.start();
        try {
            assertTrue(entered.await(1,TimeUnit.SECONDS));assertEquals("existing",queue.take());admission.taskTaken();producer.join(1500);
            assertFalse(producer.isAlive());assertNull(failure.get());assertEquals("new",queue.poll());
        } finally {queue.clear();admission.taskTaken();producer.interrupt();producer.join(1500);}
    }
    @Test void interruptedProducerKeepsTheSignalAndDoesNotAdmit() throws Exception {
        var queue=new ArrayBlockingQueue<String>(1);queue.add("existing");var admission=admission(queue);
        var reason=new AtomicReference<Reason>();var interrupted=new AtomicBoolean();var entered=new CountDownLatch(1);
        var producer=new Thread(()->{entered.countDown();try{admission.submit("new",SECOND);}catch(Refused error){reason.set(error.reason());interrupted.set(Thread.currentThread().isInterrupted());}});
        producer.start();
        try {
            assertTrue(entered.await(1,TimeUnit.SECONDS));producer.interrupt();producer.join(1500);
            assertFalse(producer.isAlive());assertEquals(Reason.INTERRUPTED,reason.get());assertTrue(interrupted.get());assertEquals("existing",queue.peek());
        } finally {queue.clear();admission.taskTaken();producer.interrupt();producer.join(1500);}
    }
    @Test void preexistingInterruptionIsNotCleared() throws Exception {
        var queue=new ArrayBlockingQueue<String>(1);var admission=admission(queue);var preserved=new AtomicBoolean();
        var producer=new Thread(()->{Thread.currentThread().interrupt();try{admission.submit("new",SECOND);}catch(Refused error){preserved.set(error.reason()==Reason.INTERRUPTED&&Thread.currentThread().isInterrupted());}});
        producer.start();producer.join(1500);assertFalse(producer.isAlive());assertTrue(preserved.get());assertTrue(queue.isEmpty());
    }
    @Test void closeWithdrawsWaitersWithoutDroppingAlreadyAdmittedTasks() throws Exception {
        var queue=new ArrayBlockingQueue<String>(1);queue.add("existing");var admission=admission(queue);
        var reason=new AtomicReference<Reason>();var entered=new CountDownLatch(1);
        var producer=new Thread(()->{entered.countDown();try{admission.submit("late",SECOND);}catch(Refused error){reason.set(error.reason());}});
        producer.start();
        try {
            assertTrue(entered.await(1,TimeUnit.SECONDS));admission.close();producer.join(1500);
            assertFalse(producer.isAlive());assertEquals(Reason.CLOSED,reason.get());assertEquals("existing",queue.poll());
            assertEquals(Reason.CLOSED,assertThrows(Refused.class,()->admission.submit("after-close",0)).reason());
        } finally {queue.clear();admission.taskTaken();producer.interrupt();producer.join(1500);}
    }
    @Test void noSubmissionCanSucceedAfterCloseReturns() throws Exception {
        for(int i=0;i<30;i++) {
            var queue=new ArrayBlockingQueue<String>(1);var admission=admission(queue);var accepted=new AtomicBoolean();var start=new CountDownLatch(1);var reason=new AtomicReference<Reason>();
            var producer=new Thread(()->{try{start.await();admission.submit("racing",SECOND);accepted.set(true);}catch(Refused refusal){reason.set(refusal.reason());}catch(InterruptedException error){Thread.currentThread().interrupt();}});
            producer.start();start.countDown();admission.close();producer.join(1500);assertFalse(producer.isAlive());
            assertEquals(accepted.get()?1:0,queue.size());if(!accepted.get())assertEquals(Reason.CLOSED,reason.get());
            assertEquals(Reason.CLOSED,assertThrows(Refused.class,()->admission.submit("too-late",0)).reason());
        }
    }
    @Test void workerFailureWakesWaitersAndRetainsTheOriginalCause() throws Exception {
        var queue=new ArrayBlockingQueue<String>(1);queue.add("existing");var admission=admission(queue);var cause=new IllegalArgumentException("native codec failed");
        var failure=new AtomicReference<Refused>();var entered=new CountDownLatch(1);
        var producer=new Thread(()->{entered.countDown();try{admission.submit("new",SECOND);}catch(Refused error){failure.set(error);}});
        producer.start();
        try {
            assertTrue(entered.await(1,TimeUnit.SECONDS));admission.failed(cause);producer.join(1500);
            assertFalse(producer.isAlive());assertEquals(Reason.FAILED,failure.get().reason());assertSame(cause,failure.get().getCause());assertEquals("existing",queue.peek());
        } finally {queue.clear();admission.taskTaken();producer.interrupt();producer.join(1500);}
    }
    @Test void nativeAndObservedWorkerTerminationRefuseNewTasks() {
        var queue=new ArrayBlockingQueue<String>(1);var stopped=new AtomicBoolean();var failure=new AtomicReference<Throwable>();
        var admission=new RecordingAdmission<>(queue,stopped::get,failure::get);stopped.set(true);
        assertEquals(Reason.STOPPED,assertThrows(Refused.class,()->admission.submit("new",0)).reason());
        stopped.set(false);admission.stopped();assertEquals(Reason.STOPPED,assertThrows(Refused.class,()->admission.submit("new",0)).reason());
        var cause=new IllegalStateException("native worker error");failure.set(cause);var refused=assertThrows(Refused.class,()->admission.submit("new",0));assertEquals(Reason.FAILED,refused.reason());assertSame(cause,refused.getCause());
        assertTrue(queue.isEmpty());
    }
    @Test void finishDrainsAndJoinsTheActualWorkerAndCanBeObservedAgain() throws Exception {
        var queue=new ArrayBlockingQueue<String>(2);var admission=admission(queue);queue.add("kept");
        var stop=new CountDownLatch(1);var entered=new CountDownLatch(1);var consumed=new AtomicReference<String>();
        var worker=new Thread(()->{admission.workerStarted();entered.countDown();try{stop.await();consumed.set(queue.poll());}catch(InterruptedException error){Thread.currentThread().interrupt();}finally{admission.stopped();}});
        worker.start();
        try {
            assertTrue(entered.await(1,TimeUnit.SECONDS));admission.finish(stop::countDown,SECOND);
            assertFalse(worker.isAlive());assertEquals("kept",consumed.get());assertTrue(queue.isEmpty());
            admission.finish(stop::countDown,SECOND);
            assertEquals(Reason.STOPPED,assertThrows(Refused.class,()->admission.submit("late",0)).reason());
        } finally {stop.countDown();worker.join(1500);}
    }
    @Test void finalizationDeadlineReportsPendingAndLeavesTheWorkerAndQueueIntact() throws Exception {
        var queue=new ArrayBlockingQueue<String>(1);var admission=admission(queue);queue.add("kept");
        var entered=new CountDownLatch(1);var release=new CountDownLatch(1);var requested=new AtomicBoolean();
        var worker=new Thread(()->{admission.workerStarted();entered.countDown();try{release.await();}catch(InterruptedException error){Thread.currentThread().interrupt();}finally{admission.stopped();}});
        worker.start();
        try {
            assertTrue(entered.await(1,TimeUnit.SECONDS));long start=System.nanoTime();
            var refused=assertThrows(Refused.class,()->admission.finish(()->requested.set(true),TimeUnit.MILLISECONDS.toNanos(20)));
            assertEquals(Reason.DRAIN_PENDING,refused.reason());assertFalse(RecordingAdmission.isNormalCloseRefusal(true,refused));assertTrue(System.nanoTime()-start>=TimeUnit.MILLISECONDS.toNanos(20));
            assertTrue(worker.isAlive());assertTrue(requested.get());assertEquals("kept",queue.peek());
            assertEquals(Reason.CLOSED,assertThrows(Refused.class,()->admission.submit("late",0)).reason());
            release.countDown();worker.join(1500);admission.finish(()->{},SECOND);
        } finally {release.countDown();worker.join(1500);}
    }
    @Test void stoppedFlagDoesNotSubstituteForActualThreadRetirement() throws Exception {
        var admission=admission(new ArrayBlockingQueue<>(1));var reported=new CountDownLatch(1);var release=new CountDownLatch(1);
        var worker=new Thread(()->{admission.workerStarted();admission.stopped();reported.countDown();try{release.await();}catch(InterruptedException error){Thread.currentThread().interrupt();}});
        worker.start();
        try {
            assertTrue(reported.await(1,TimeUnit.SECONDS));
            assertEquals(Reason.DRAIN_PENDING,assertThrows(Refused.class,()->admission.finish(()->{},TimeUnit.MILLISECONDS.toNanos(20))).reason());
            assertTrue(worker.isAlive());release.countDown();worker.join(1500);admission.finish(()->{},SECOND);
        } finally {release.countDown();worker.join(1500);}
    }
    @Test void interruptedFinalizerPreservesTheSignalAndKeepsPendingOwnership() throws Exception {
        var admission=admission(new ArrayBlockingQueue<>(1));var entered=new CountDownLatch(1);var release=new CountDownLatch(1);var requested=new CountDownLatch(1);
        var worker=new Thread(()->{admission.workerStarted();entered.countDown();try{release.await();}catch(InterruptedException error){Thread.currentThread().interrupt();}finally{admission.stopped();}});
        var reason=new AtomicReference<Reason>();var preserved=new AtomicBoolean();
        var finalizer=new Thread(()->{try{admission.finish(requested::countDown,SECOND);}catch(Refused error){reason.set(error.reason());preserved.set(Thread.currentThread().isInterrupted());}});
        worker.start();
        try {
            assertTrue(entered.await(1,TimeUnit.SECONDS));finalizer.start();assertTrue(requested.await(1,TimeUnit.SECONDS));finalizer.interrupt();finalizer.join(1500);
            assertFalse(finalizer.isAlive());assertEquals(Reason.INTERRUPTED,reason.get());assertTrue(preserved.get());assertTrue(worker.isAlive());
            release.countDown();worker.join(1500);admission.finish(()->{},SECOND);
        } finally {release.countDown();finalizer.interrupt();finalizer.join(1500);worker.join(1500);}
    }
    @Test void finalizationRetainsWorkerFailureAfterActualRetirement() throws Exception {
        var queue=new ArrayBlockingQueue<String>(1);var admission=admission(queue);var cause=new IllegalStateException("native write failed");
        var worker=new Thread(()->{admission.workerStarted();admission.failed(cause);admission.stopped();});worker.start();worker.join(1500);
        var refused=assertThrows(Refused.class,()->admission.finish(()->{},SECOND));
        assertFalse(worker.isAlive());assertEquals(Reason.FAILED,refused.reason());assertSame(cause,refused.getCause());
    }
    @Test void workerCannotWaitForItsOwnRetirement() throws Exception {
        var admission=admission(new ArrayBlockingQueue<>(1));var rejected=new AtomicBoolean();
        var worker=new Thread(()->{admission.workerStarted();try{admission.finish(()->{},SECOND);}catch(IllegalStateException expected){rejected.set(true);}finally{admission.stopped();}});
        worker.start();worker.join(1500);assertFalse(worker.isAlive());assertTrue(rejected.get());
    }

}
