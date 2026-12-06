package design.inherent.skyweavecompat.accessories;

import com.llamalad7.mixinextras.MixinExtrasBootstrap;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import design.inherent.skyweavecompat.rendering.TestMixinService;
import java.lang.reflect.InvocationTargetException;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import org.joml.Vector3d;
import org.lwjgl.system.MemoryStack;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.service.MixinService;
import static org.junit.jupiter.api.Assertions.*;

/** Actual beta interface/copyInto and native Accessories collector; controlled scissor, no GPU. */
public final class AccessoriesSodiumProbe {
    private static final String TARGET = "io.wispforest.accessories.client.MPOATVConstructingVertexConsumer";
    private static final String SCREEN = "io.wispforest.accessories.client.gui.AccessoriesScreen";
    public static void main(String[] args) throws Exception {
        boolean repaired = args[0].equals("repaired"), server = args[0].equals("server");
        MixinBootstrap.init(); var service = (TestMixinService) MixinService.getService();
        var transformer = service.transformer(); MixinEnvironment.getCurrentEnvironment().setActiveTransformer(transformer);
        MixinExtrasBootstrap.init();
        MixinEnvironment.getDefaultEnvironment().setSide(server ? MixinEnvironment.Side.SERVER : MixinEnvironment.Side.CLIENT);
        Mixins.addConfiguration("accessories-sodium-original.mixins.json");
        if (repaired || server) Mixins.addConfiguration("accessories-sodium-test.mixins.json");
        byte[] original;
        try (var in = service.getResourceAsStream(TARGET.replace('.', '/') + ".class")) { original = in.readAllBytes(); }
        byte[] transformed = transformer.transformClassBytes(TARGET, TARGET, original);
        if (server) {
            assertArrayEquals(original, transformed);
            System.out.println("PASS Accessories Sodium server: client target byte-identical"); return;
        }
        var before = new ClassNode(); new ClassReader(original).accept(before, 0);
        var after = new ClassNode(); new ClassReader(transformed).accept(after, 0);
        for (var method : before.methods) {
            var actual = after.methods.stream().filter(m -> m.name.equals(method.name) && m.desc.equals(method.desc)).findFirst().orElseThrow();
            assertEquals(code(method), code(actual), "native method changed: " + method.name);
        }
        var loader = new ClassLoader(AccessoriesSodiumProbe.class.getClassLoader()) {
            @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!name.equals(TARGET) && !name.equals(SCREEN) && !name.startsWith("net.caffeinemc.mods.sodium."))
                    return super.loadClass(name, resolve);
                synchronized (getClassLoadingLock(name)) {
                    Class<?> loaded = findLoadedClass(name);
                    if (loaded == null) try {
                        byte[] bytes;
                        if (name.equals(TARGET)) bytes = transformed;
                        else if (name.equals(SCREEN)) bytes = scissorOwner();
                        else try (var in = service.getResourceAsStream(name.replace('.', '/') + ".class")) {
                            if (in == null) throw new ClassNotFoundException(name);
                            bytes = in.readAllBytes();
                        }
                        loaded = defineClass(name, bytes, 0, bytes.length);
                    } catch (java.io.IOException e) { throw new ClassNotFoundException(name, e); }
                    if (resolve) resolveClass(loaded); return loaded;
                }
            }
        };
        var type = Class.forName(TARGET, true, loader);
        var writer = Class.forName("net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter", true, loader);
        var copy = writer.getMethod("copyInto", writer, MemoryStack.class, long.class, int.class, VertexFormat.class);
        assertNotNull(writer.getMethod("sodium$push", MemoryStack.class, long.class, int.class, VertexFormat.class));
        List<VertexFormat> formats = List.of(
                VertexFormat.builder().add("Position", VertexFormatElement.POSITION).build(),
                VertexFormat.builder().add("Color", VertexFormatElement.COLOR).add("Position", VertexFormatElement.POSITION)
                        .add("UV0", VertexFormatElement.UV0).build());
        float[][] points = {{-4, -3, 2}, {90, 88, -6}, {115, 0, 13}, {12, 14, 1}};
        int cases = 0;
        for (var format : formats) for (int count : new int[]{0, 1, 4}) try (var stack = MemoryStack.stackPush()) {
            int stride = format.getVertexSize(), offset = format.getOffset(VertexFormatElement.POSITION);
            var bytes = stack.malloc(Math.max(1, count * stride));
            for (int i = 0; i < bytes.capacity(); i++) bytes.put(i, (byte) 0x5A);
            for (int i = 0; i < count; i++) for (int axis = 0; axis < 3; axis++) bytes.putFloat(i * stride + offset + axis * 4, points[i][axis]);
            byte[] preserved = new byte[bytes.capacity()]; bytes.get(0, preserved);
            var collector = type.getConstructor().newInstance();
            long pointer = org.lwjgl.system.MemoryUtil.memAddress(bytes);
            try {
                copy.invoke(null, collector, stack, pointer, count, format);
                assertTrue(repaired, "unmodified beta interface unexpectedly succeeded");
            } catch (InvocationTargetException failure) {
                if (repaired || !(failure.getCause() instanceof AbstractMethodError)) throw failure;
                System.out.println("PASS original Accessories Sodium: actual copyInto reproduces AbstractMethodError"); return;
            }
            byte[] unchanged = new byte[bytes.capacity()]; bytes.get(0, unchanged); assertArrayEquals(preserved, unchanged);
            var reference = type.getConstructor().newInstance();
            for (int i = 0; i < count; i++) type.getMethod("addVertex", float.class, float.class, float.class)
                    .invoke(reference, points[i][0], points[i][1], points[i][2]);
            for (String field : List.of("minX", "minY", "minZ", "maxX", "maxY", "maxZ")) {
                var f = type.getDeclaredField(field); f.setAccessible(true); assertEquals(f.getDouble(reference), f.getDouble(collector), field);
            }
            assertEquals(type.getMethod("meanPos").invoke(reference), type.getMethod("meanPos").invoke(collector));
            cases++;
        }
        assertTrue(repaired); assertEquals(6, cases);
        System.out.println("PASS repaired Accessories Sodium: 6 actual copyInto cases, native bounds/mean/scissor, input bytes and original methods retained");
    }
    private static String code(MethodNode method) {
        var out = new StringBuilder();
        for (var insn : method.instructions) {
            if (insn.getOpcode() < 0) continue;
            out.append(insn.getOpcode()).append(':');
            if (insn instanceof VarInsnNode n) out.append(n.var);
            else if (insn instanceof FieldInsnNode n) out.append(n.owner).append(n.name).append(n.desc);
            else if (insn instanceof MethodInsnNode n) out.append(n.owner).append(n.name).append(n.desc);
            else if (insn instanceof LdcInsnNode n) out.append(n.cst);
            else if (insn instanceof IntInsnNode n) out.append(n.operand);
            else if (insn instanceof TypeInsnNode n) out.append(n.desc);
            else if (insn instanceof IincInsnNode n) out.append(n.var).append('/').append(n.incr);
            out.append(';');
        }
        return out.toString();
    }
    private static byte[] scissorOwner() {
        var w = new ClassWriter(ClassWriter.COMPUTE_MAXS); String name = SCREEN.replace('.', '/');
        w.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        w.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "SCISSOR_BOX", "Lorg/joml/Vector4i;", null, null).visitEnd();
        var m = w.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null); m.visitCode();
        m.visitTypeInsn(Opcodes.NEW, "org/joml/Vector4i"); m.visitInsn(Opcodes.DUP);
        m.visitInsn(Opcodes.ICONST_0); m.visitInsn(Opcodes.ICONST_0); m.visitIntInsn(Opcodes.BIPUSH, 100); m.visitIntInsn(Opcodes.BIPUSH, 100);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "org/joml/Vector4i", "<init>", "(IIII)V", false);
        m.visitFieldInsn(Opcodes.PUTSTATIC, name, "SCISSOR_BOX", "Lorg/joml/Vector4i;"); m.visitInsn(Opcodes.RETURN); m.visitMaxs(0, 0); m.visitEnd(); w.visitEnd(); return w.toByteArray();
    }
}
