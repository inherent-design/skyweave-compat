package design.inherent.skyweavecompat.terrain;

import static org.junit.jupiter.api.Assertions.*;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ResourceProvidersTest {
    @Test void includeOnlyInstalledRootsAndKeepIndependentSwitches() {
        assertTrue(ResourceProviders.roots(Map.of()).isEmpty());
        var data = ResourceProviders.roots(Map.of("create", false, "createpropulsion", true));
        assertEquals(5, data.size());
        var zinc = data.get("create:zinc_ore");
        assertEquals("create:config_filter", zinc.get("filter"));
        assertEquals(false, zinc.get("disabled"));
        assertEquals("6.0.10", zinc.get("version"));
        assertEquals(4, data.values().stream().filter(m -> Boolean.TRUE.equals(m.get("disabled"))).count());
        assertEquals(1, data.values().stream().filter(m -> m.get("guide").equals("platinum")).count());
        assertThrows(UnsupportedOperationException.class, () -> zinc.put("disabled", true));
        assertEquals(1, ResourceProviders.roots(Map.of("create", true)).size());
    }
}
