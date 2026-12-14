package design.inherent.skyweavecompat;

import java.io.ByteArrayInputStream;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import static org.junit.jupiter.api.Assertions.*;

class RetiredWorldNativeContractTest {
    private ClassNode read(byte[] bytes) {
        var node = new ClassNode(); new ClassReader(bytes).accept(node, 0); return node;
    }

    @Test void grappleJournalOwnsOnlyUuidSetsAndUsesTheMapInterfaceAtBothTickSites() throws Exception {
        byte[] bytes;
        try (var input = getClass().getResourceAsStream("/META-INF/jarjar/grapplemod-compat-sable-1.0+1.21.1.neoforge-compat.jar")) {
            assertNotNull(input); bytes = input.readAllBytes();
        }
        assertEquals("128633ae5c9ea2c20698f8a9a66046e109b79247b3a212cb71d0984b34c50858",
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
        ClassNode node = null;
        try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry())
                if (entry.getName().equals("com/weaversworkshop/grapplemod/compat/sable/SableCompatModule.class")) node = read(zip.readAllBytes());
        }
        assertNotNull(node);
        var field = node.fields.stream().filter(f -> f.name.equals("lastSeen")).findFirst().orElseThrow();
        assertEquals("Ljava/util/Map;", field.desc);
        assertEquals("Ljava/util/Map<Lnet/minecraft/server/level/ServerLevel;Ljava/util/Set<Ljava/util/UUID;>;>;", field.signature);
        assertTrue((field.access & Opcodes.ACC_FINAL) != 0);
        int writes = 0, reads = 0;
        for (var method : node.methods) for (var instruction : method.instructions)
            if (instruction instanceof FieldInsnNode f && f.owner.equals(node.name) && f.name.equals("lastSeen")) {
                if (f.getOpcode() == Opcodes.PUTFIELD) { assertEquals("<init>", method.name); writes++; }
                else { assertEquals(Opcodes.GETFIELD, f.getOpcode()); assertEquals("onLevelTickEndInner", method.name); reads++; }
            }
        assertEquals(1, writes); assertEquals(2, reads);
    }

    @Test void copycatsOwnsOneImmediateStartingEventSupplierAndKeepsItsNativeSetter() throws Exception {
        ClassNode node;
        try (var input = getClass().getResourceAsStream("/com/copycatsplus/copycats/neoforge/CopycatsImpl.class")) {
            assertNotNull(input); node = read(input.readAllBytes());
        }
        var start = node.methods.stream().filter(m -> m.name.equals("serverStarting")).findFirst().orElseThrow();
        assertEquals("(Lnet/neoforged/neoforge/event/server/ServerStartingEvent;)V", start.desc);
        int setters = 0, returns = 0;
        for (var instruction : start.instructions) {
            if (instruction instanceof MethodInsnNode m && m.owner.equals("com/copycatsplus/copycats/utility/LogicalSidedProvider")
                    && m.name.equals("setServer")) { assertEquals("(Ljava/util/function/Supplier;)V", m.desc); setters++; }
            if (instruction.getOpcode() == Opcodes.RETURN) returns++;
        }
        assertEquals(1, setters); assertEquals(1, returns);
    }
}
