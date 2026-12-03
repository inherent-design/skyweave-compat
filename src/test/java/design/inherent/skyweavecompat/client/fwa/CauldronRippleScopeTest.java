/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client.fwa;

import static org.junit.jupiter.api.Assertions.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class CauldronRippleScopeTest {
    @Test void anObservedWithdrawalCannotBeUndoneByALaterMatchingAppearance() {
        var source = new CauldronRipples.Source(null, null, null);
        assertNull(source.retiredReason());
        assertNull(source.retire("resources_changed"));
        assertNull(source.retire("surface_material_changed"));
        assertEquals("resources_changed", source.retiredReason());
        assertNull(CauldronRipples.surface(source));
    }
    @Test void nestedNativeCallsRestoreTheirActualProducerEvenOnException() {
        // Scope mechanics only: these sentinels do not pretend to be admitted world/model inputs.
        var outer = new CauldronRipples.Source(null, null, null);
        var inner = new CauldronRipples.Source(null, null, null);
        var failure = new IllegalStateException("native failure");
        assertNull(CauldronRipples.producer());
        CauldronRipples.within(outer, () -> {
            assertSame(outer, CauldronRipples.producer());
            assertSame(failure, assertThrows(IllegalStateException.class, () -> CauldronRipples.within(inner, () -> {
                assertSame(inner, CauldronRipples.producer()); throw failure;
            })));
            assertSame(outer, CauldronRipples.producer());
            CauldronRipples.within(null, () -> assertNull(CauldronRipples.producer()));
            assertSame(outer, CauldronRipples.producer());
        });
        assertNull(CauldronRipples.producer());
    }

    @Test void anotherThreadCannotInheritTheNativeProducer() throws Exception {
        var seen = new AtomicReference<CauldronRipples.Source>();
        CauldronRipples.within(new CauldronRipples.Source(null, null, null), () -> {
            var thread = new Thread(() -> seen.set(CauldronRipples.producer()));
            thread.start();
            try { thread.join(); } catch (InterruptedException e) { throw new AssertionError(e); }
        });
        assertNull(seen.get()); assertNull(CauldronRipples.producer());
    }
}
