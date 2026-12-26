package design.inherent.reflection;

import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ReflectionMixinPluginTest {
    @Test void onlyAdmitsAvailableHooks() {
        String iris="1.8.14-beta.1+mc1.21.1";
        assertTrue(ReflectionMixinPlugin.select(Map.of("veil","4.6.0")).isEmpty());
        assertEquals(3,ReflectionMixinPlugin.select(Map.of("veil","4.6.1","iris",iris)).size());
        assertTrue(ReflectionMixinPlugin.select(Map.of("veil","4.6.2","iris",iris)).isEmpty());
        assertFalse(ReflectionMixinPlugin.select(Map.of("veil","4.6.0","iris",iris)).contains("MirrorTerrainMixin"));
        assertTrue(ReflectionMixinPlugin.select(Map.of("veil","4.6.0","iris",iris,"sodium","0.8.15+mc1.21.1")).contains("MirrorTerrainMixin"));
        assertFalse(ReflectionMixinPlugin.select(Map.of("veil","4.6.0","iris",iris,"sodium","next")).contains("MirrorTerrainMixin"));
        assertTrue(ReflectionMixinPlugin.select(Map.of("iris",iris)).isEmpty());
        assertTrue(ReflectionMixinPlugin.select(Map.of("veil","4.6.0","iris","next")).isEmpty());
        assertEquals(3,ReflectionMixinPlugin.select(Map.of("veil","4.6.0","iris",iris)).size());
        assertTrue(ReflectionMixinPlugin.select(Map.of("veil","4.6.0","iris",iris,"distanthorizons","3.4.1")).contains("MirrorLodMixin"));
        assertTrue(ReflectionMixinPlugin.select(Map.of("veil","4.6.0","iris",iris,"distanthorizons","3.5.0")).contains("MirrorLodMixin"));
        assertFalse(ReflectionMixinPlugin.select(Map.of("veil","4.6.0","iris",iris,"distanthorizons","next")).contains("MirrorLodMixin"));
        assertEquals(4,ReflectionMixinPlugin.select(Map.of("veil","4.6.0","iris",iris,"mc2_interactivefoliage","2.3.1")).size());
    }
}
