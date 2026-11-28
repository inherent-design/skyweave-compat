package design.inherent.skyweavecompat.parachutist;

import design.inherent.skyweavecompat.rendering.TestMixinService;
import java.io.PrintWriter;
import java.io.StringWriter;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.client.event.InputEvent;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.util.TraceMethodVisitor;
import org.objectweb.asm.util.Textifier;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.service.MixinService;
import static org.junit.jupiter.api.Assertions.*;

/** Real released-class transformation, followed by extracted handler execution without a game window. */
public final class DedicatedDeploymentProbe {
    public static void main(String[] args) throws Exception {
        MixinBootstrap.init();
        var side = MixinEnvironment.Side.valueOf(args[0]);
        MixinEnvironment.getDefaultEnvironment().setSide(side);
        Mixins.addConfiguration("parachutist-deployment-test.mixins.json");
        var service = (TestMixinService) MixinService.getService();
        String name = "com.diggydwarff.parachutist.client.ParachutistClient";
        byte[] original;
        try (var input = service.getResourceAsStream(name.replace('.', '/') + ".class")) {
            original = input.readAllBytes();
        }
        byte[] transformed = service.transformer().transformClassBytes(name, name, original);
        if (side == MixinEnvironment.Side.SERVER) {
            assertArrayEquals(original, transformed, "client adapter must not transform on dedicated servers");
        } else {
            var before = node(original);
            var after = node(transformed);
            assertEquals(body(method(before, "clientTick")), body(method(after, "clientTick")),
                    "original rebindable deployment-key and roll handler must remain unchanged");
            var handler = after.methods.stream().filter(m -> m.name.endsWith("skyweave$dedicatedDeployment"))
                    .findFirst().orElseThrow();
            var mouse = method(after, "mouse");
            var calls = java.util.Arrays.stream(mouse.instructions.toArray())
                    .filter(i -> i instanceof MethodInsnNode call && call.name.equals(handler.name)).count();
            assertEquals(1, calls, "actual native mouse handler must invoke the injected guard once");
            var extracted = new MethodNode(Opcodes.ASM9, handler.access, handler.name, handler.desc, null, null);
            handler.accept(extracted);
            extracted.name = "check";
            extracted.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;
            extracted.visibleAnnotations = null;
            extracted.invisibleAnnotations = null;
            extracted.localVariables = null;
            for (var instruction : extracted.instructions.toArray()) {
                if (instruction instanceof FrameNode) extracted.instructions.remove(instruction);
                if (instruction instanceof VarInsnNode variable) {
                    assertTrue(variable.var > 0, "guard must not read the native client instance");
                    variable.var--;
                }
            }
            var generated = new ClassNode();
            generated.version = Opcodes.V21;
            generated.access = Opcodes.ACC_PUBLIC;
            generated.name = "ExtractedDeploymentGuard";
            generated.superName = "java/lang/Object";
            generated.methods.add(extracted);
            var writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
            generated.accept(writer);
            class Loader extends ClassLoader {
                Class<?> define(byte[] bytes) { return defineClass("ExtractedDeploymentGuard", bytes, 0, bytes.length); }
            }
            var check = new Loader().define(writer.toByteArray()).getMethod("check",
                    InputEvent.InteractionKeyMappingTriggered.class, CallbackInfo.class);
            int cases = 0;
            for (int button : new int[]{0, 1, 2}) for (var hand : InteractionHand.values())
                for (boolean cancelled : new boolean[]{false, true}) for (boolean swing : new boolean[]{false, true}) {
                    var event = new InputEvent.InteractionKeyMappingTriggered(button, null, hand);
                    event.setCanceled(cancelled);
                    event.setSwingHand(swing);
                    var callback = new CallbackInfo("mouse", true);
                    check.invoke(null, event, callback);
                    assertTrue(callback.isCancelled(), "only the provider shortcut must return early");
                    assertEquals(cancelled, event.isCanceled(), "leave other interaction owners' cancellation intact");
                    assertEquals(swing, event.shouldSwingHand(), "leave native swing policy intact");
                    cases++;
                }
            assertEquals(24, cases);
        }
        System.out.println("PASS: " + side + " dedicated deployment transformation; no native flight acceptance claimed");
    }

    private static ClassNode node(byte[] bytes) {
        var node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }
    private static MethodNode method(ClassNode node, String name) {
        return node.methods.stream().filter(m -> m.name.equals(name)).findFirst().orElseThrow();
    }
    private static String body(MethodNode method) {
        var text = new Textifier();
        method.accept(new TraceMethodVisitor(text));
        var result = new StringWriter();
        text.print(new PrintWriter(result));
        return result.toString();
    }
}
