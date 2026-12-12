package design.inherent.skyweavecompat.maps;

import design.inherent.skyweavecompat.mixin.client.HoofprintStorageMixin;
import java.util.HashMap;
import java.util.Map;
import java.util.ConcurrentModificationException;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import static org.junit.jupiter.api.Assertions.*;

class HoofprintStorageTest {
    /** Execute the actual adapter handler; native get/clear operations below are its public protocol. */
    @SuppressWarnings("unchecked")
    private static Map<Object, Object> installed() throws Exception {
        var field = HoofprintStorageMixin.class.getDeclaredField("INSTANCES"); field.setAccessible(true);
        field.set(null, new HashMap<>());
        var initialize = HoofprintStorageMixin.class.getDeclaredMethod("skyweave$serializeRegistry", CallbackInfo.class);
        initialize.setAccessible(true); initialize.invoke(null, new CallbackInfo("<clinit>", false));
        return (Map<Object, Object>) field.get(null);
    }

    @Test void originalHashMapProtocolReproducesConcurrentModification() throws Exception {
        var original = new HashMap<Object, Object>();
        var entered = new CountDownLatch(1); var finish = new CountDownLatch(1);
        try (var executor = Executors.newSingleThreadExecutor()) {
            var lookup = executor.submit(() -> original.computeIfAbsent("overworld", key -> {
                entered.countDown(); await(finish); return new Object();
            }));
            try {
                assertTrue(entered.await(5, TimeUnit.SECONDS));
                original.put("nether", new Object());
            } finally { finish.countDown(); }
            var failure = assertThrows(ExecutionException.class, () -> lookup.get(5, TimeUnit.SECONDS));
            assertInstanceOf(ConcurrentModificationException.class, failure.getCause());
        }
    }

    @Test void disconnectWaitsForAnInFlightFactoryThenClearsTheWholeRegistry() throws Exception {
        var instances = installed(); var entered = new CountDownLatch(1);
        var finish = new CountDownLatch(1); var disconnectStarted = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var lookup = executor.submit(() -> instances.computeIfAbsent("overworld", key -> {
                entered.countDown(); await(finish); return new Object();
            }));
            Future<?> disconnect = null;
            try {
                assertTrue(entered.await(5, TimeUnit.SECONDS));
                disconnect = executor.submit(() -> { disconnectStarted.countDown(); instances.clear(); });
                assertTrue(disconnectStarted.await(5, TimeUnit.SECONDS));
                var clearing = disconnect;
                assertThrows(TimeoutException.class, () -> clearing.get(150, TimeUnit.MILLISECONDS));
            } finally { finish.countDown(); }
            lookup.get(5, TimeUnit.SECONDS); disconnect.get(5, TimeUnit.SECONDS);
            assertTrue(instances.isEmpty(), "A pre-disconnect factory must not repopulate a closed session");
        }
    }

    @Test void nativeFactoriesKeepTheirIdentityAndDisconnectAllowsFreshStorage() throws Exception {
        var instances = installed(); var calls = new AtomicInteger();
        java.util.function.Function<Object, Object> factory = key -> { calls.incrementAndGet(); return new Object(); };
        Object first = instances.computeIfAbsent("overworld", factory);
        assertSame(first, instances.computeIfAbsent("overworld", factory));
        assertNotSame(first, instances.computeIfAbsent("nether", factory));
        assertEquals(2, calls.get()); instances.clear();
        assertNotSame(first, instances.computeIfAbsent("overworld", factory));
        assertEquals(3, calls.get());
    }

    private static void await(CountDownLatch latch) {
        try { if (!latch.await(5, TimeUnit.SECONDS)) throw new AssertionError("Bounded factory wait expired"); }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new AssertionError(interrupted); }
    }
}
