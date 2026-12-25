/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.client;

import java.util.*;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;
import static org.junit.jupiter.api.Assertions.*;

class CeilingPassTest {
    @Test void theInstalledPassOnlyUsesTheReturnedWorldTarget() throws Exception {
        try (var bytes = getClass().getResourceAsStream("NightCeiling.class")) {
            assertNotNull(bytes);
            var node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.SKIP_FRAMES);
            var stages = new ArrayList<String>();
            var render = new ArrayList<String>();
            var draw = new ArrayList<String>();
            var uniforms = new HashSet<String>();
            for (var method : node.methods) for (var step : method.instructions) {
                if (step instanceof FieldInsnNode f && f.owner.endsWith("RenderLevelStageEvent$Stage"))
                    stages.add(f.name);
                if (step instanceof LdcInsnNode c && c.cst instanceof String name && name.startsWith("Sky"))
                    uniforms.add(name);
                if (!(step instanceof MethodInsnNode call)) continue;
                if (method.name.equals("render")) render.add(call.name);
                if (method.name.equals("draw")) draw.add(call.name);
                assertFalse(Set.of("glBindFramebuffer", "_glBindFramebuffer", "bindWrite", "bindRead",
                        "glReadPixels", "glClear", "clearDepth", "drawWithShader").contains(call.name), call.name);
                assertFalse(call.owner.startsWith("net/irisshaders/"));
            }
            assertEquals(List.of("AFTER_LEVEL"), stages);
            assertEquals(Set.of("SkyView", "SkyProjection", "SkyPixel", "SkyPhase", "SkyMoon[0]"), uniforms);
            assertTrue(render.contains("mainSurface") && render.indexOf("getMainRenderTarget") >= 0);
            assertTrue(render.indexOf("mainSurface") < render.indexOf("begin"));
            assertEquals(1, Collections.frequency(render, "draw"));
            assertEquals(3, Collections.frequency(draw, "upload"));
            for (var uniform : List.of("glUniform1f", "glUniform3fv")) {
                assertTrue(draw.indexOf(uniform) > draw.indexOf("_glUseProgram"));
                assertTrue(draw.indexOf(uniform) < draw.indexOf("draw"));
            }
            assertEquals(1, Collections.frequency(draw, "draw"));
            for (var name : List.of("depthFunc", "depthMask", "_glUseProgram")) {
                assertTrue(draw.indexOf(name) >= 0 && draw.indexOf(name) < draw.indexOf("draw"));
                assertTrue(draw.lastIndexOf(name) > draw.indexOf("draw"));
            }
        }
    }

    @Test void fullMoonSamplesOnlyTheCentralFaceAtBothResolutions() {
        for (int scale : new int[]{1, 2}) {
            var rgb = CeilingMoon.sample(128 * scale, 64 * scale, (x, y) ->
                    0xff000000 | (y / scale << 8) | (x / scale));
            assertNotNull(rgb);
            assertEquals(192, rgb.length);
            for (int i = 0; i < 64; i++) {
                assertEquals((12 + i % 8) / 255f, rgb[i * 3]);
                assertEquals((12 + i / 8) / 255f, rgb[i * 3 + 1]);
                assertEquals(0f, rgb[i * 3 + 2]);
            }
        }
        assertNull(CeilingMoon.sample(128, 64, (x, y) -> 0x00ffffff));
        assertNull(CeilingMoon.sample(8192, 4092, (x, y) -> fail()));
        assertNull(CeilingMoon.sample(128, 128, (x, y) -> fail()));
    }

    private static double depth(Matrix4f clip, float height, float z) {
        var p = clip.transform(new Vector4f(0, height, z, 1));
        return .5 + .5 * p.z / p.w;
    }

    @Test void halfPixelJitterCanLoseTheOldTieWithoutChangingTheProjectedOutline() {
        int cases = 0, lost = 0;
        for (float height : new float[]{23, 61, 93, 125}) {
            for (int pixels : new int[]{540, 720, 1080, 2160}) {
                for (int pitch : new int[]{0, 6, 7, 16}) {
                    var angle = (float) Math.toRadians(pitch);
                    var clip = new Matrix4f().perspective((float) Math.toRadians(70), 16f/9, .05f, 768)
                            .rotateX((float) (-Math.PI/2) + angle);
                    var plane = new Matrix4f(clip).invert().transpose().transform(new Vector4f(0,1,0,-height));
                    double slope = (Math.abs(plane.x) * 9 / 16 + Math.abs(plane.y)) / pixels / Math.abs(plane.z);
                    // Independent ray-plane calculation at the center pixel.
                    double expected = 2 * .05 * 768 / (768 - .05) * Math.tan(Math.toRadians(35))
                            * Math.sin(angle) / (pixels * height);
                    assertEquals(expected, slope, 1e-9);
                    if (slope > .00000024) lost++;
                    double bias = .00000024 + Math.min(slope, .000002);
                    double z = depth(clip, height, 0);
                    assertTrue(z - bias / 2 < z - slope / 2);
                    assertTrue(z - bias / 2 > depth(clip, height - 1, 0) + slope / 2 + 1.0 / (1 << 24));
                    cases++;
                }
            }
        }
        assertEquals(64, cases);
        assertTrue(lost > 0 && lost < cases);
    }
}
