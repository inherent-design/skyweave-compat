/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.accessories;

import com.bawnorton.mixinsquared.adjuster.tools.AdjustableAnnotationNode;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;
import static org.junit.jupiter.api.Assertions.*;

final class CuriosBindingAdjusterTest {
    private static final String TARGET = "top.theillusivec4.curios.common.data.CuriosEntityManager";
    private static final String MIXIN = "io.wispforest.accessories_compat.curios.mixin.CuriosEntityManagerMixin";
    private static final String RESOLVE = "buildEntitySlotsWithTags(Lnet/minecraft/core/Registry;)V";

    private static AdjustableAnnotationNode annotation(int ordinal) {
        var site = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        site.visit("value", "INVOKE"); site.visit("target", "Ljava/util/Map;entrySet()Ljava/util/Set;"); site.visit("ordinal", ordinal);
        var annotation = new AnnotationNode("Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;");
        annotation.visit("method", List.of("apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V"));
        annotation.visit("at", List.of(site));
        return AdjustableAnnotationNode.fromNode(annotation);
    }
    private static MethodNode handler() {
        return new MethodNode(0, "test", "(Ljava/util/Map;Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;)Ljava/util/Set;", null, null);
    }

    @Test void captureTargetsTheActualResolvedEntityBuilderMapIn961() throws Exception {
        var adjusted = new CuriosBindingAdjuster().adjust(List.of(TARGET), MIXIN, handler(), annotation(2));
        assertEquals(List.of(RESOLVE), adjusted.get("method").orElseThrow());
        var sites = adjusted.<List<AnnotationNode>>get("at").orElseThrow();
        assertEquals(1, AdjustableAnnotationNode.fromNode(sites.getFirst()).get("ordinal").orElseThrow());
        var nativeClass = new ClassNode();
        try (var stream = getClass().getClassLoader().getResourceAsStream(TARGET.replace('.', '/') + ".class")) {
            assertNotNull(stream); new ClassReader(stream).accept(nativeClass, 0);
        }
        var nativeMethod = nativeClass.methods.stream().filter(m -> (m.name + m.desc).equals(RESOLVE)).findFirst().orElseThrow();
        int ordinal = 0; String field = null; boolean captured = false;
        for (var instruction : nativeMethod.instructions) {
            if (instruction instanceof FieldInsnNode access && access.owner.equals(nativeClass.name)) field = access.name;
            if (instruction instanceof MethodInsnNode call && call.owner.equals("java/util/Map") && call.name.equals("entrySet")) {
                if (ordinal++ == 1) { assertEquals("pendingEntitySlots", field); captured = true; }
            }
        }
        assertTrue(captured, "Missing resolved native map capture");
    }

    @Test void changedOrForeignCaptureIsNotSilentlyRetargeted() {
        var adjuster = new CuriosBindingAdjuster();
        assertThrows(IllegalStateException.class, () -> adjuster.adjust(List.of(TARGET), MIXIN, handler(), annotation(1)));
        var original = annotation(2);
        assertSame(original, adjuster.adjust(List.of(TARGET), "foreign.Mixin", handler(), original));
        assertSame(original, adjuster.adjust(List.of("foreign.Target"), MIXIN, handler(), original));
    }
}
