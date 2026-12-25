package design.inherent.skyweavecompat;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ServerRepliesTest {
    @Test void inlineWorkerCannotInspectOwnerStateOrResolveARecipient() throws InterruptedException {
        var inspections = new AtomicInteger();
        var replies = new AtomicInteger();
        var delivery = ServerReplies.onOwner(Runnable::run, () -> {
            inspections.incrementAndGet();
            return true;
        });
        Thread.ofPlatform().start(() -> delivery.execute(replies::incrementAndGet)).join();
        assertEquals(0, inspections.get());
        assertEquals(0, replies.get());
        delivery.execute(replies::incrementAndGet);
        assertEquals(1, inspections.get());
        assertEquals(1, replies.get());
    }

    @Test void queuedRepliesBelongToTheOriginalServerUntilItStops() throws InterruptedException {
        var queue = new ConcurrentLinkedQueue<Runnable>();
        var live = new AtomicBoolean(true);
        var old = ServerReplies.onOwner(queue::add, live::get);
        var replies = new AtomicInteger();
        Thread.ofPlatform().start(() -> {
            old.execute(replies::incrementAndGet);
            old.execute(replies::incrementAndGet);
        }).join();
        assertEquals(0, replies.get());
        queue.remove().run();
        assertEquals(1, replies.get());

        live.set(false);
        var replacement = ServerReplies.onOwner(queue::add, () -> true);
        replacement.execute(() -> replies.addAndGet(10));
        queue.remove().run();
        assertEquals(1, replies.get());
        queue.remove().run();
        assertEquals(11, replies.get());
        assertTrue(queue.isEmpty());
    }
}
