/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.injection.struct.MemberInfo;
import static org.junit.jupiter.api.Assertions.*;

/** Exercise the real selector parser: javac alone does not validate injection descriptors. */
class CanopyPacketMixinSyntaxTest {
    @Test void declaredPacketTargetsPassTheNativeSelectorGrammar() throws Exception {
        var node = new ClassNode();
        try (var input = getClass().getClassLoader().getResourceAsStream(
                "design/inherent/skyweavecompat/mixin/interaction/SkyboundCanopyMovementMixin.class")) {
            assertNotNull(input);
            new ClassReader(input).accept(node, ClassReader.SKIP_CODE);
        }
        var targets = new ArrayList<String>();
        for (var method : node.methods) {
            collect(method.visibleAnnotations, targets);
            collect(method.invisibleAnnotations, targets);
        }
        assertEquals(2, targets.size(), "Both invocation and field selectors must be inspected");
        for (var target : targets) assertDoesNotThrow(() -> MemberInfo.parse(target, null).validate(), target);
    }

    @Test void javapStyleColonIsNotAMethodSelector() {
        assertThrows(org.spongepowered.asm.mixin.injection.struct.InvalidMemberDescriptorException.class,
                () -> MemberInfo.parse("Lexample/Vector;applyAsMotionTo:(Ljava/lang/Object;)V", null).validate());
    }

    private static void collect(Object value, List<String> targets) {
        if (value instanceof List<?> values) values.forEach(v -> collect(v, targets));
        if (!(value instanceof AnnotationNode annotation) || annotation.values == null) return;
        if (annotation.desc.equals("Lorg/spongepowered/asm/mixin/injection/At;")) {
            for (int i = 0; i < annotation.values.size(); i += 2)
                if (annotation.values.get(i).equals("target")) targets.add((String) annotation.values.get(i + 1));
        }
        annotation.values.forEach(v -> collect(v, targets));
    }
}
