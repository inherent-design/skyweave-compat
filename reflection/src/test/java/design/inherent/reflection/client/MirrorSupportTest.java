/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MirrorSupportTest {
    @Test void optionalRenderers() {
        String iris="1.8.14-beta.1+mc1.21.1";
        assertFalse(MirrorSupport.available(null,null));
        assertFalse(MirrorSupport.available(null,iris));
        assertTrue(MirrorSupport.available("4.6.1",iris));
        assertFalse(MirrorSupport.available("4.6.2",iris));
        assertFalse(MirrorSupport.available("4.6.0","unknown"));
        assertTrue(MirrorSupport.available("4.6.0",null));
        assertTrue(MirrorSupport.available("4.6.0",iris));
    }
}
