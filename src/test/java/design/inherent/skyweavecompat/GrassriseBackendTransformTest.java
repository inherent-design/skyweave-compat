package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.bootstrap.GrassriseBackend;
import design.inherent.skyweavecompat.bootstrap.GrassriseTransformer;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import static org.junit.jupiter.api.Assertions.*;

class GrassriseBackendTransformTest {
    private static ClassNode original(String name) throws Exception {
        try (var input = GrassriseBackendTransformTest.class.getResourceAsStream("/" + name.replace('.', '/') + ".class")) {
            assertNotNull(input, name);var node = new ClassNode();new ClassReader(input.readAllBytes()).accept(node, 0);return node;
        }
    }
    private static byte[] bytes(ClassNode node) {
        var output = new ClassWriter(0);node.accept(output);return output.toByteArray();
    }
    private static Class<?> loaded(ClassNode node) throws Exception {
        String name = node.name.replace('/', '.');byte[] code = bytes(node);
        return new ClassLoader(GrassriseBackendTransformTest.class.getClassLoader()) {
            @Override protected Class<?> loadClass(String requested, boolean resolve) throws ClassNotFoundException {
                if (!requested.equals(name)) return super.loadClass(requested, resolve);
                var found = findLoadedClass(name);if (found == null) found = defineClass(name, code, 0, code.length);
                if (resolve) resolveClass(found);return found;
            }
        }.loadClass(name);
    }

    @Test void actualNativeSelectorChangesOnlyTheExactClientBetaTuple() throws Exception {
        var original = original(GrassriseBackend.INTEGRATION);
        var baseline = loaded(original).getMethod("select", boolean.class, String.class, String.class);
        GrassriseTransformer.adapt(original);
        var repaired = loaded(original).getMethod("select", boolean.class, String.class, String.class);
        for (boolean client : new boolean[]{false, true}) for (String mc : new String[]{null, "1.21.1", "1.21.2"})
            for (String sodium : new String[]{null, GrassriseBackend.STABLE, GrassriseBackend.BETA, "future", "0.9.0"}) {
                String nativeResult = baseline.invoke(null, client, mc, sodium).toString();
                boolean added = client && "1.21.1".equals(mc) && GrassriseBackend.BETA.equals(sodium);
                assertEquals(added ? "SODIUM" : nativeResult, repaired.invoke(null, client, mc, sodium).toString());
            }
    }

    @Test void actualNativeShaderPredicatePreservesStableAndAllOtherRefusals() throws Exception {
        var original = original(GrassriseBackend.SHADER_INTEGRATION);
        var baseline = loaded(original).getMethod("supports", String.class, String.class, String.class);
        GrassriseTransformer.adapt(original);
        var repaired = loaded(original).getMethod("supports", String.class, String.class, String.class);
        for (String mc : new String[]{null, "1.21.1", "1.21.2"})
            for (String sodium : new String[]{null, GrassriseBackend.STABLE, GrassriseBackend.BETA, "future"})
                for (String iris : new String[]{null, GrassriseBackend.IRIS, "future"}) {
                    boolean added = "1.21.1".equals(mc) && GrassriseBackend.BETA.equals(sodium) && GrassriseBackend.IRIS.equals(iris);
                    assertEquals(added || (boolean) baseline.invoke(null, mc, sodium, iris), repaired.invoke(null, mc, sodium, iris));
                }
    }

    @Test void nativeSafetyBodyAndEmitterChangeOnlyTheirExactVersionAndAbiCall() throws Exception {
        var gate = original(GrassriseBackend.RUNTIME_GATE);byte[] before = bytes(gate);GrassriseTransformer.adapt(gate);
        int versions = 0;
        for (var method : gate.methods) for (var instruction : method.instructions)
            if (instruction instanceof LdcInsnNode literal && GrassriseBackend.BETA.equals(literal.cst)) {
                literal.cst = GrassriseBackend.STABLE;versions++;
            }
        assertEquals(1, versions);assertArrayEquals(before, bytes(gate));
        var emitter = original(GrassriseBackend.EMITTER);before = bytes(emitter);GrassriseTransformer.adapt(emitter);
        int calls = 0;
        for (var method : emitter.methods) for (var instruction : method.instructions)
            if (instruction instanceof MethodInsnNode call && call.name.equals("sodium$getY")) { call.name = "getY";calls++; }
        assertEquals(1, calls);assertArrayEquals(before, bytes(emitter));
    }

    @Test void releasePortUsesItsOwnExactVersionAndKeepsNativeSafety() throws Exception {
        var backend = original(GrassriseBackend.INTEGRATION);
        GrassriseTransformer.adapt(backend, GrassriseBackend.RELEASE);
        var select = loaded(backend).getMethod("select", boolean.class, String.class, String.class);
        assertEquals("SODIUM", select.invoke(null, true, "1.21.1", GrassriseBackend.RELEASE).toString());
        assertNotEquals("SODIUM", select.invoke(null, true, "1.21.1", GrassriseBackend.BETA).toString());
        var shaders = original(GrassriseBackend.SHADER_INTEGRATION);
        GrassriseTransformer.adapt(shaders, GrassriseBackend.RELEASE);
        var supports = loaded(shaders).getMethod("supports", String.class, String.class, String.class);
        assertEquals(true, supports.invoke(null, "1.21.1", GrassriseBackend.RELEASE, GrassriseBackend.IRIS));
        assertEquals(false, supports.invoke(null, "1.21.1", GrassriseBackend.RELEASE, "future"));
        var gate = original(GrassriseBackend.RUNTIME_GATE);byte[] before = bytes(gate);
        GrassriseTransformer.adapt(gate, GrassriseBackend.RELEASE);
        int changes = 0;
        for (var method : gate.methods) for (var instruction : method.instructions)
            if (instruction instanceof LdcInsnNode literal && GrassriseBackend.RELEASE.equals(literal.cst)) {
                literal.cst = GrassriseBackend.STABLE;changes++;
            }
        assertEquals(1, changes);assertArrayEquals(before, bytes(gate));
        var untouched = original(GrassriseBackend.INTEGRATION);before = bytes(untouched);
        assertThrows(IllegalArgumentException.class, () -> GrassriseTransformer.adapt(untouched, "0.8.15+mc1.21.1"));
        assertArrayEquals(before, bytes(untouched));
    }

    @Test void changedNativeContractsRefuseWithoutPartialEdits() throws Exception {
        for (String target : new String[]{GrassriseBackend.INTEGRATION, GrassriseBackend.SHADER_INTEGRATION,
                GrassriseBackend.RUNTIME_GATE, GrassriseBackend.EMITTER}) {
            var node = original(target);
            for (var method : node.methods) for (var instruction : method.instructions) {
                if (instruction instanceof LdcInsnNode literal && GrassriseBackend.STABLE.equals(literal.cst)) literal.cst = "future";
                if (instruction instanceof MethodInsnNode call && call.name.equals("getY")) call.name = "futureY";
            }
            byte[] before = bytes(node);assertThrows(IllegalStateException.class, () -> GrassriseTransformer.adapt(node));
            assertArrayEquals(before, bytes(node), target);
        }
    }
}
