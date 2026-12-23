/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.prison;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import static org.junit.jupiter.api.Assertions.*;

/** Pin the optional injection without defining Chalk or its transitive networking classes. */
class PrisonChalkContractTest {
    private static final String PACKET =
            "io.github.mortuusars.chalk.network.packet.serverbound.DestroyMarkServerboundPacket";
    private static final String HANDLER =
            "handle(Lnet/minecraft/network/protocol/PacketFlow;Lnet/minecraft/world/entity/player/Player;)Z";
    private static final String ROOT = "design/inherent/skyweavecompat/";

    private static ClassNode compiled(String name) throws IOException {
        try (var input = PrisonChalkContractTest.class.getResourceAsStream("/" + ROOT + name + ".class")) {
            assertNotNull(input, name);
            var node = new ClassNode();
            new ClassReader(input).accept(node, ClassReader.SKIP_FRAMES | ClassReader.SKIP_DEBUG);
            return node;
        }
    }

    private static Object value(AnnotationNode annotation, String name) {
        for (int i = 0; i < annotation.values.size(); i += 2)
            if (name.equals(annotation.values.get(i))) return annotation.values.get(i + 1);
        return fail("Missing " + annotation.desc + " " + name);
    }

    private static List<String> calls(MethodNode method) {
        var calls = new ArrayList<String>();
        for (var instruction : method.instructions)
            if (instruction instanceof MethodInsnNode call) calls.add(call.owner + "." + call.name);
        return calls;
    }

    @Test void interceptsOnlyTheRecordedServerHandlerBeforeErasure() throws IOException {
        var mixin = compiled("mixin/prison/ChalkEraseMixin");
        var target = mixin.invisibleAnnotations.stream()
                .filter(a -> a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;")).findFirst().orElseThrow();
        assertEquals(List.of(PACKET), value(target, "targets"));
        assertEquals(false, value(target, "remap"));
        var callback = mixin.methods.stream()
                .filter(m -> m.name.equals("skyweave$validateErasure")).findFirst().orElseThrow();
        var injection = callback.visibleAnnotations.stream()
                .filter(a -> a.desc.equals("Lorg/spongepowered/asm/mixin/injection/Inject;")).findFirst().orElseThrow();
        assertEquals(List.of(HANDLER), value(injection, "method"));
        assertEquals(true, value(injection, "cancellable"));
        assertEquals(1, value(injection, "require"));
        assertEquals(1, value(injection, "allow"));
        var at = (List<?>) value(injection, "at");
        assertEquals(1, at.size());
        assertEquals("HEAD", value((AnnotationNode) at.getFirst(), "value"));
        var calls = calls(callback);
        assertTrue(calls.contains(ROOT + "prison/PrisonChalk.allowErasure"));
        assertTrue(calls.contains("org/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable.setReturnValue"));
    }

    @Test void admissionReadsTheNativeTargetAndSupportWithoutLoadingTerrain() throws IOException {
        var admission = compiled("prison/PrisonChalk").methods.stream()
                .filter(m -> m.name.equals("allowErasure")).findFirst().orElseThrow();
        var calls = calls(admission);
        assertTrue(calls.contains(PACKET.replace('.', '/') + ".pos"));
        assertTrue(calls.contains(PACKET.replace('.', '/') + ".face"));
        assertEquals(2, calls.stream().filter("design/inherent/skyweaveprison/MarkAccess.nearby"::equals).count());
        assertTrue(calls.contains("net/minecraft/server/level/ServerChunkCache.getChunkNow"));
        assertFalse(calls.stream().anyMatch(c -> c.endsWith(".getChunk") || c.endsWith(".setBlock")
                || c.endsWith(".destroyBlock") || c.endsWith(".removeBlock")));
    }
}
