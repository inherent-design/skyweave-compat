package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.client.flashback.RecordingFailure;
import design.inherent.skyweavecompat.client.flashback.RecordingFailureSlot;
import java.nio.file.Path;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import static org.junit.jupiter.api.Assertions.*;

@Timeout(10)
class RecordingFailureSlotTest {
    private static RecordingFailure failure(String cause) { return new RecordingFailure("custom_task",Path.of("recording"),new IllegalStateException(cause)); }
    @Test void concurrentProducersKeepOneCauseAndScheduleOneOwnerCallback() throws Exception {
        var slot=new RecordingFailureSlot();var factories=new AtomicInteger();var schedules=new AtomicInteger();var start=new CountDownLatch(1);
        var pool=Executors.newFixedThreadPool(8);
        try {
            var futures=new java.util.ArrayList<Future<RecordingFailure>>();
            for(int i=0;i<24;i++){int id=i;futures.add(pool.submit(()->{start.await();var fault=slot.record(()->{factories.incrementAndGet();return failure("producer"+id);});if(slot.schedule(fault))schedules.incrementAndGet();return fault;}));}
            start.countDown();for(var future:futures){var observed=future.get(2,TimeUnit.SECONDS);assertSame(slot.get(),observed);}
            assertEquals(1,factories.get());assertEquals(1,schedules.get());assertTrue(slot.beginHandling(slot.get()));assertFalse(slot.beginHandling(slot.get()));
        } finally {start.countDown();pool.shutdownNow();assertTrue(pool.awaitTermination(2,TimeUnit.SECONDS));}
    }
    @Test void clientCanHandleBeforeTheScheduledCallbackWithoutDoubleEffects() {
        var slot=new RecordingFailureSlot();var fault=slot.record(()->failure("original"));assertTrue(slot.schedule(fault));
        assertTrue(slot.beginHandling(fault));assertFalse(slot.beginHandling(fault));assertFalse(slot.schedule(fault));
        assertSame(fault,slot.record(()->failure("later")));assertEquals("original",slot.get().getCause().getMessage());
    }
    @Test void unrelatedFailureCannotTakeTheRecorderOwnership() {
        var slot=new RecordingFailureSlot();var own=slot.record(()->failure("own"));var foreign=failure("foreign");
        assertFalse(slot.schedule(foreign));assertFalse(slot.beginHandling(foreign));assertFalse(slot.schedule(null));
        assertTrue(slot.beginHandling(own));assertSame(own,slot.get());
    }
}
