package design.inherent.skyweavecompat.rendering;

import com.bawnorton.mixinsquared.adjuster.tools.AdjustableAnnotationNode;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import static org.junit.jupiter.api.Assertions.*;

class VeilFluidNormalsAdjusterTest {
    private static final String MIXIN = "foundry.veil.forge.mixin.compat.sodium.DefaultFluidRendererMixin";
    private static final String TARGET = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer";

    private static MethodNode handler() throws Exception {
        try (var archive = new java.util.zip.ZipFile(System.getProperty("skyweave.test.legacyVeil"))) {
            var entry = archive.getEntry(MIXIN.replace('.', '/') + ".class");
            assertNotNull(entry);
            var bytes = archive.getInputStream(entry).readAllBytes();
            // Released 4.3.2 and 4.4.0 ship this identical class; the actual 4.4.0 native control is separate.
            assertEquals("e1e3fb4937b53a88c1ce2e03fb1953e333b835b9ff118758eb129da72533dab3",
                    java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes)));
            var node = new ClassNode(); new ClassReader(bytes).accept(node, 0);
            return node.methods.stream().filter(m -> m.name.equals("bufferNormal")).findFirst().orElseThrow();
        }
    }
    private static AdjustableAnnotationNode injection(MethodNode method) {
        return AdjustableAnnotationNode.fromNode(method.visibleAnnotations.stream()
                .filter(a -> a.desc.equals("Lorg/spongepowered/asm/mixin/injection/Inject;")).findFirst().orElseThrow());
    }
    private static String instructions(MethodNode method, boolean normalize) {
        var out = new StringBuilder();
        for (var i : method.instructions) {
            out.append(i.getType()).append(':').append(i.getOpcode());
            if (i instanceof MethodInsnNode call) out.append(':').append(call.owner).append(':')
                    .append(normalize ? call.name.replace("sodium$getFaceNormal", "getFaceNormal") : call.name)
                    .append(':').append(call.desc).append(':').append(call.itf);
            out.append('\n');
        }
        return out.toString();
    }
    @Test void portsOnlyTheNativeLookupAndInjectionSelector() throws Exception {
        var method = handler(); var before = instructions(method, false); var annotation = injection(method);
        var result = new VeilFluidNormalsAdjuster().adjust(List.of(TARGET), MIXIN, method, annotation);
        assertEquals(before, instructions(method, true));
        assertTrue(instructions(method, false).contains("sodium$getFaceNormal"));
        assertFalse(instructions(method, false).contains(":getFaceNormal:"));
        var site = AdjustableAnnotationNode.fromNode(result.<List<AnnotationNode>>get("at").orElseThrow().getFirst());
        assertEquals("Lnet/caffeinemc/mods/sodium/client/model/quad/ModelQuadView;sodium$getTexV(I)F", site.get("target").orElseThrow());
    }
    @Test void unrelatedMixinRemainsUntouched() throws Exception {
        var method = handler(); var before = instructions(method, false); var annotation = injection(method);
        assertSame(annotation, new VeilFluidNormalsAdjuster().adjust(List.of(TARGET), "foreign.Mixin", method, annotation));
        assertEquals(before, instructions(method, false));
    }
    @Test void changedSelectorRefusesBeforeChangingNativeCode() throws Exception {
        var method = handler(); var before = instructions(method, false); var annotation = injection(method);
        var site = AdjustableAnnotationNode.fromNode(annotation.<List<AnnotationNode>>get("at").orElseThrow().getFirst());
        site.set("target", "foreign:changed"); annotation.set("at", List.of(site));
        assertThrows(IllegalStateException.class, () -> new VeilFluidNormalsAdjuster().adjust(List.of(TARGET), MIXIN, method, annotation));
        assertEquals(before, instructions(method, false));
    }
}
