package design.inherent.skyweavecompat;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import static org.junit.jupiter.api.Assertions.*;

/** Exact upstream field ownership is checked without starting or saving a server. */
class ExposureLifecycleNativeContractTest {
    private ClassNode read(String name) throws Exception {
        try (var input = getClass().getResourceAsStream("/" + name + ".class")) {
            assertNotNull(input, name);
            var node = new ClassNode();
            new ClassReader(input).accept(node, 0);
            return node;
        }
    }

    @Test void nativeInitializationOwnsBothStaticRootsAndRepositoryHasAnInstanceOwner() throws Exception {
        String prefix = "io/github/mortuusars/exposure/";
        var server = read(prefix + "ExposureServer");
        for (var entry : new String[][]{{"vault", "ExposureRepository"}, {"frameHistory", "ExposureFrameHistory"}}) {
            var field = server.fields.stream().filter(f -> f.name.equals(entry[0])).findFirst().orElseThrow();
            assertEquals("L" + prefix + "world/level/storage/" + entry[1] + ";", field.desc);
            assertTrue((field.access & Opcodes.ACC_STATIC) != 0);
            assertEquals(0, field.access & Opcodes.ACC_FINAL);
            var init = server.methods.stream().filter(m -> m.name.equals("init")).findFirst().orElseThrow();
            int writes = 0;
            for (var instruction : init.instructions)
                if (instruction instanceof FieldInsnNode f && f.getOpcode() == Opcodes.PUTSTATIC
                        && f.owner.equals(server.name) && f.name.equals(entry[0])) writes++;
            assertEquals(1, writes);
        }
        var repository = read(prefix + "world/level/storage/ExposureRepository");
        var owner = repository.fields.stream().filter(f -> f.name.equals("server")).findFirst().orElseThrow();
        assertEquals("Lnet/minecraft/server/MinecraftServer;", owner.desc);
        assertEquals(0, owner.access & Opcodes.ACC_STATIC);
        assertTrue((owner.access & Opcodes.ACC_FINAL) != 0);
    }
}
