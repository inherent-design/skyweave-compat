package design.inherent.skyweavecompat.rendering;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AmbientOcclusionTest {
    @Test void selectsTheExistingFallbackOnlyForTheAffectedCompilerAndShader() {
        String version = "4.6.0 Metal - 90.5 (gla 1.3.0)";
        String shader = """
                #version 330 core
                GetSpiralOcclusion()
                #ifdef GL_ARB_derivative_control
                dFdxFine(viewPos.xyz) + dFdyFine(viewPos.xyz)
                #else
                dFdx(viewPos.xyz) + dFdy(viewPos.xyz)
                #endif
                """;
        assertEquals(shader.replace("#ifdef GL_ARB_derivative_control", "#if 0"), AmbientOcclusion.source(shader, version));
        assertSame(shader, AmbientOcclusion.source(shader, "4.1 Metal"));
        assertSame(shader, AmbientOcclusion.source(shader, null));
        assertSame(shader, AmbientOcclusion.source(shader, version.replace("1.3.0", "1.3.1")));
        String other = shader.replace("GetSpiralOcclusion", "Other");
        assertSame(other, AmbientOcclusion.source(other, version));
        String missing = shader.replace("dFdx(", "other(");
        assertSame(missing, AmbientOcclusion.source(missing, version));
    }
}
