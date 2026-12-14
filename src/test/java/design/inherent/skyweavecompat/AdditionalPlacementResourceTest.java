package design.inherent.skyweavecompat;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import static org.junit.jupiter.api.Assertions.*;

class AdditionalPlacementResourceTest {
    @Test void actualApTargetStillOwnsOnePrivateRecursivePropertyWalkerAndBothCallers() throws Exception {
        var node = new ClassNode();
        try (var input = getClass().getResourceAsStream("/com/firemerald/additionalplacements/client/resources/APDynamicResources.class")) {
            assertNotNull(input); new ClassReader(input).accept(node, 0);
        }
        var targets = node.methods.stream().filter(method -> method.name.equals("parseBlockstates")).toList();
        assertEquals(1, targets.size()); var target = targets.getFirst();
        assertTrue((target.access & Opcodes.ACC_PRIVATE) != 0);
        assertEquals("(Lnet/minecraft/world/level/block/state/BlockState;Ljava/util/List;ILjava/lang/String;Ljava/util/function/BiConsumer;)V", target.desc);
        int calls = 0, valueEnumerations = 0;
        for (var method : node.methods) for (var instruction : method.instructions)
            if (instruction instanceof MethodInsnNode call) {
                if (call.owner.equals(node.name) && call.name.equals("parseBlockstates")) {
                    assertTrue(method.name.startsWith("lambda$listResources$") || method.name.startsWith("lambda$parseBlockstates$")); calls++;
                }
                if (method == target && call.owner.equals("net/minecraft/world/level/block/state/properties/Property")
                        && call.name.equals("getAllValues")) valueEnumerations++;
            }
        assertEquals(2, calls); assertEquals(1, valueEnumerations);
    }
}
