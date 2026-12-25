package design.inherent.skyweavecompat.beyond;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ContactSamplingScopeTest {
    @Test void nestedFailureRestoresOuterGridAndRootRetires() {
        assertFalse(ContactSamplingScope.unique());
        assertThrows(IllegalStateException.class, () -> ContactSamplingScope.prepare(0, 0, 0, 2, 2, 2, 2));
        try (var outer = ContactSamplingScope.open()) {
            ContactSamplingScope.prepare(0, 0, 0, 2, 12, 20, 4);
            assertTrue(ContactSamplingScope.unique());
            assertTrue(ContactSamplingScope.thinX());
            assertFalse(ContactSamplingScope.thinZ());
            assertThrows(IllegalArgumentException.class, () -> {
                try (var inner = ContactSamplingScope.open()) {
                    assertFalse(ContactSamplingScope.unique());
                    ContactSamplingScope.prepare(0, 0, 0, 1 << 26, 12, 2, 4);
                    assertFalse(ContactSamplingScope.unique());
                    assertFalse(ContactSamplingScope.thinX());
                    assertTrue(ContactSamplingScope.thinZ());
                    throw new IllegalArgumentException("native failure");
                }
            });
            assertTrue(ContactSamplingScope.unique());
            assertTrue(ContactSamplingScope.thinX());
            assertFalse(ContactSamplingScope.thinZ());
        }
        assertFalse(ContactSamplingScope.unique());
        assertFalse(ContactSamplingScope.thinX());
        assertFalse(ContactSamplingScope.thinZ());
    }
    @Test void independentBoundsPreserveDensityAndUnsafeNativeFallback() {
        try (var scope = ContactSamplingScope.open(false, true, 3, 10)) {
            ContactSamplingScope.prepare(0, 0, 0, 2, 11, 2, 4);
            assertEquals(4, ContactSamplingScope.firstY()); assertEquals(8, ContactSamplingScope.lastY());
            assertFalse(ContactSamplingScope.sampling()); assertFalse(ContactSamplingScope.unique());
            assertFalse(ContactSamplingScope.thinX()); assertFalse(ContactSamplingScope.thinZ());
        }
        try (var scope = ContactSamplingScope.open(true, true, 3, 10)) {
            ContactSamplingScope.prepare(0, 0, 0, 2, 11, 2, 4);
            assertEquals(3, ContactSamplingScope.firstY()); assertEquals(9, ContactSamplingScope.lastY());
            assertTrue(ContactSamplingScope.unique()); assertTrue(ContactSamplingScope.thinX());
            ContactSamplingScope.prepare(0, 0, 0, 2, 4096, 2, 4);
            assertEquals(0, ContactSamplingScope.firstY()); assertEquals(4096, ContactSamplingScope.lastY());
            assertFalse(ContactSamplingScope.unique());
        }
        assertFalse(ContactSamplingScope.sampling());
    }
    @Test void independentWorkerDoesNotInheritInvocation() throws Exception {
        try (var scope = ContactSamplingScope.open()) {
            ContactSamplingScope.prepare(0, 0, 0, 2, 2, 2, 2);
            var observed = new java.util.concurrent.atomic.AtomicBoolean(true);
            var worker = new Thread(() -> observed.set(ContactSamplingScope.unique()));
            worker.start(); worker.join();
            assertFalse(observed.get());
            assertTrue(ContactSamplingScope.unique());
        }
    }
}
