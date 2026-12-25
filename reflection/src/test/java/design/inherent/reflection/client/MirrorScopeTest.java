package design.inherent.reflection.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MirrorScopeTest {
    @Test void scopeDoesNotEscapeRenderThread() throws Exception {
        assertFalse(MirrorScope.active());
        try {
            MirrorScope.enter();
            assertTrue(MirrorScope.active());
            var other=new java.util.concurrent.FutureTask<>(MirrorScope::active);
            Thread.startVirtualThread(other);
            assertFalse(other.get());
        } finally {
            MirrorScope.clear();
        }
        assertFalse(MirrorScope.active());
    }
}
