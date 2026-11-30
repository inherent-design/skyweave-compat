package design.inherent.skyweavecompat;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

class ChunkUnloadOwnerContractTest {
    @Test void nativeSyntheticCallbackAndHookUseTheSameArgumentOrder() throws Exception {
        var nativeClass = read("net/minecraft/server/level/ChunkMap.class");
        assertEquals(1, nativeClass.methods.stream().filter(method -> method.name.equals("lambda$scheduleUnload$12")
                && method.desc.equals("(Lnet/minecraft/server/level/ChunkHolder;J)V")).count());
        var mixin = read("design/inherent/skyweavecompat/mixin/runtime/ChunkUnloadOwnerMixin.class");
        var hook = mixin.methods.stream().filter(method -> method.name.equals("skyweave$unloadOwner")).findFirst().orElseThrow();
        assertEquals("(Lnet/minecraft/server/level/ChunkHolder;JLorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V", hook.desc);
    }

    private static ClassNode read(String name) throws Exception {
        try (var input = ChunkUnloadOwnerContractTest.class.getClassLoader().getResourceAsStream(name)) {
            assertNotNull(input, name);
            var node = new ClassNode();
            new ClassReader(input).accept(node, ClassReader.SKIP_CODE);
            return node;
        }
    }
}
