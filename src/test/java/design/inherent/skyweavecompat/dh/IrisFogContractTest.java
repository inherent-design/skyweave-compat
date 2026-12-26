package design.inherent.skyweavecompat.dh;

import static org.junit.jupiter.api.Assertions.*;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

class IrisFogContractTest {
    @Test void pinnedCallbackWritesOnlyTheFogDrawModeThroughThisRedirect() throws Exception {
        var callback = new ClassNode();
        try (var input = getClass().getResourceAsStream("/net/irisshaders/iris/compat/dh/LodRendererEvents$2.class")) {
            assertNotNull(input);
            new ClassReader(input).accept(callback, 0);
        }
        var modes = new HashSet<String>();
        int writes = 0;
        for (var method : callback.methods) {
            if (!method.name.equals("beforeRender")) continue;
            for (var insn : method.instructions) {
                if (insn instanceof FieldInsnNode field && field.owner.endsWith("/EDhApiFogDrawMode"))
                    modes.add(field.name);
                if (insn instanceof MethodInsnNode call
                        && call.owner.equals("com/seibel/distanthorizons/api/interfaces/config/IDhApiConfigValue")
                        && call.name.equals("setValue") && call.desc.equals("(Ljava/lang/Object;)Z"))
                    writes++;
            }
        }
        assertEquals(Set.of("FOG_ENABLED", "FOG_DISABLED"), modes);
        assertEquals(1, writes);
    }
}
