/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.rendering;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;
import static org.junit.jupiter.api.Assertions.*;

/** Check pass ordering in the actual pinned providers without loading a game. */
class PrisonSkyPipelineTest {
    private MethodNode method(String type, String method) throws Exception {
        try (var stream = getClass().getResourceAsStream("/" + type + ".class")) {
            assertNotNull(stream, type);
            var node = new ClassNode();
            new ClassReader(stream).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            var matches = node.methods.stream().filter(m -> m.name.equals(method)).toList();
            assertEquals(1, matches.size(), type + "." + method);
            return matches.getFirst();
        }
    }

    private List<String> steps(MethodNode method) {
        var names = new ArrayList<String>();
        for (var instruction : method.instructions) {
            if (instruction instanceof MethodInsnNode c) names.add(c.name);
            if (instruction instanceof FieldInsnNode f && f.name.startsWith("AFTER_")) names.add(f.name);
        }
        return names;
    }

    private void inOrder(List<String> names, String... sequence) {
        int from = 0;
        for (String step : sequence) {
            int offset = names.subList(from, names.size()).indexOf(step);
            assertTrue(offset >= 0, () -> step + " in " + names);
            from += offset + 1;
        }
    }

    @Test void lastStageFollowsTheLevelAndPrecedesHandDepthClear() throws Exception {
        var path = steps(method("net/minecraft/client/renderer/GameRenderer", "renderLevel"));
        inOrder(path, "renderLevel", "AFTER_LEVEL", "dispatchRenderStage", "clear", "renderItemInHand");
        assertEquals(1, Collections.frequency(path, "AFTER_LEVEL"));
        assertFalse(path.subList(path.indexOf("renderLevel"), path.indexOf("dispatchRenderStage")).contains("clear"));
    }

    @Test void irisCompositesBeforeReturningTheMainTarget() throws Exception {
        var hook = method("net/irisshaders/iris/mixin/MixinLevelRenderer", "iris$endLevelRender");
        assertTrue(hook.visibleAnnotations.stream().anyMatch(a -> a.desc.endsWith("/Inject;")
                && a.values.contains(List.of("renderLevel"))));
        inOrder(steps(hook), "renderTranslucent", "finalizeLevelRendering");
        String pipeline = "net/irisshaders/iris/pipeline/";
        inOrder(steps(method(pipeline + "IrisRenderingPipeline", "beginLevelRendering")),
                "getMainRenderTarget", "getDepthTextureId", "resizeIfNeeded");
        inOrder(steps(method(pipeline + "IrisRenderingPipeline", "finalizeLevelRendering")),
                "renderAll", "renderFinalPass");
        var pass = steps(method(pipeline + "FinalPassRenderer", "renderFinalPass"));
        inOrder(pass, "getMainRenderTarget", "getColorTextureId", "renderQuad", "bindWrite", "_glUseProgram");
        assertFalse(pass.contains("clear"));
    }
}
