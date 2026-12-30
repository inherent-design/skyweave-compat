package design.inherent.skyweavecompat.rendering;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class IslandFogTest {
    @Test void onlyOneStockFogPass() {
        var stock = """
                uniform float uFogVerticalScale;
                uniform float uFarFogRange;
                uniform float uFarFogDensity;
                uniform int uFogFalloffType;
                vec3 vertexWorldPos = calcViewPosition(fragmentDepth, uInvMvmProj);
                float farFogThickness = getFarFogThickness(activeDistance);
                fragColor.a = clamp(mixedFogThickness, 0.0, 1.0);
                """;
        var patched = IslandFog.adapt(stock);
        assertTrue(patched.toString().contains("uniform vec3 uSkyweaveAir;"));
        assertTrue(patched.toString().contains("uniform float uSkyweaveNear;"));
        assertTrue(patched.toString().contains("uFogFalloffType == 0 || uFarFogDensity > 0.0"));
        assertTrue(patched.toString().contains("(shift * weight + haze * (1.0 - weight)) * (1.0 - weight)"));
        for (String token : new String[]{"uFarFogDensity", "uFarFogRange", "uFogFalloffType"}) {
            var changed = stock.replace(token, "external");
            assertSame(changed, IslandFog.adapt(changed));
        }
        var conflict = stock + "uniform float uSkyweaveNear;";
        assertSame(conflict, IslandFog.adapt(conflict));
        assertSame(patched, IslandFog.adapt(patched));
        assertEquals(stock + stock, IslandFog.adapt(stock + stock));
        var external = stock.replace("calcViewPosition", "sampleExternal");
        assertSame(external, IslandFog.adapt(external));
    }
}
