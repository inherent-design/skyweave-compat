package design.inherent.skyweavecompat.rendering;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.Map;
import org.objectweb.asm.*;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.*;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import static org.junit.jupiter.api.Assertions.*;

/** Executes transformed wrappers with controlled input admission, without GLFW or an editor. */
final class VeilInputProbe {
    public static final class Binding {}
    public static final class Admission {
        static boolean admitted;
        static int calls;
        public static boolean active(Binding binding) { calls++; return admitted; }
    }
    static void verify(TestMixinService service, IMixinTransformer transformer) throws Exception {
        String target = "foundry.veil.forge.VeilForgeClientEvents";
        byte[] original;
        try (var in = service.getResourceAsStream(target.replace('.', '/') + ".class")) { original = in.readAllBytes(); }
        var before = new ClassNode(); new ClassReader(original).accept(before, 0);
        for (String name : new String[]{"keyPressed", "mousePressed"}) {
            var method = before.methods.stream().filter(m -> m.name.equals(name)).findFirst().orElseThrow();
            // The released event handler matches only the input code: no modifier admission.
            assertTrue(java.util.Arrays.stream(method.instructions.toArray()).anyMatch(i -> i instanceof MethodInsnNode c && c.name.startsWith("matches")));
            assertFalse(java.util.Arrays.stream(method.instructions.toArray()).anyMatch(i -> i instanceof MethodInsnNode c && c.name.equals("isActiveAndMatches")));
        }
        var source = new ClassNode();
        new ClassReader(transformer.transformClassBytes(target, target, original)).accept(source, 0);
        for (String name : new String[]{"keyPressed", "mousePressed"}) {
            var method = source.methods.stream().filter(m -> m.name.equals(name)).findFirst().orElseThrow();
            assertEquals(1, java.util.Arrays.stream(method.instructions.toArray()).filter(i -> i instanceof MethodInsnNode c
                    && (c.name.endsWith("$keyboard") || c.name.endsWith("$mouse"))).count());
        }
        source.methods.removeIf(m -> !m.name.endsWith("$keyboard") && !m.name.endsWith("$mouse"));
        assertEquals(2, source.methods.size());
        source.fields.clear(); source.interfaces.clear(); source.innerClasses.clear(); source.nestHostClass = null;
        source.visibleAnnotations = null; source.invisibleAnnotations = null;
        for (var method : source.methods) {
            method.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;
            method.visibleAnnotations = null; method.invisibleAnnotations = null;
        }
        String prefix = "design/inherent/skyweavecompat/rendering/VeilInputProbe$";
        var writer = new ClassWriter(0);
        source.accept(new ClassRemapper(writer, new SimpleRemapper(Map.of(source.name, "ExtractedVeilInput",
                "net/minecraft/client/KeyMapping", prefix + "Binding",
                "design/inherent/skyweavecompat/client/input/NativeInputAdmission", prefix + "Admission"))));
        class Loader extends ClassLoader { Class<?> define(byte[] b) { return defineClass("ExtractedVeilInput", b, 0, b.length); } }
        var type = new Loader().define(writer.toByteArray());
        var binding = new Binding();
        for (var method : type.getDeclaredMethods()) {
            boolean keyboard = method.getName().endsWith("$keyboard");
            for (boolean matches : new boolean[]{false, true}) for (boolean admitted : new boolean[]{false, true}) {
                Admission.admitted = admitted; Admission.calls = 0;
                int[] originalCalls = {0};
                Operation<Boolean> operation = args -> {
                    originalCalls[0]++;
                    assertSame(binding, args[0]); assertEquals(41, args[1]);
                    if (keyboard) assertEquals(17, args[2]);
                    return matches;
                };
                Object actual = keyboard ? method.invoke(null, binding, 41, 17, operation)
                        : method.invoke(null, binding, 41, operation);
                assertEquals(matches && admitted, actual);
                assertEquals(1, originalCalls[0]);
                assertEquals(matches ? 1 : 0, Admission.calls);
            }
        }
    }
}
