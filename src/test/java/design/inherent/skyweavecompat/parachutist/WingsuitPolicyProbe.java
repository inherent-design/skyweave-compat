/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.parachutist;

import design.inherent.skyweavecompat.rendering.TestMixinService;
import java.io.PrintWriter;
import java.io.StringWriter;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.util.TraceMethodVisitor;
import org.objectweb.asm.util.Textifier;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.service.MixinService;
import static org.junit.jupiter.api.Assertions.*;

/** Actual release transformation; native control separately proves gameplay and inventory effects. */
public final class WingsuitPolicyProbe {
    public static void main(String[] args) throws Exception {
        MixinBootstrap.init();
        var side = MixinEnvironment.Side.valueOf(args[0]);
        MixinEnvironment.getDefaultEnvironment().setSide(side);
        Mixins.addConfiguration("parachutist-wingsuit-test.mixins.json");
        var service = (TestMixinService) MixinService.getService();
        var transformer = service.transformer();
        for (var name : java.util.List.of("ParachuteState", "ParachuteItem", "WingsuitRig")) {
            String target = "com.diggydwarff.parachutist." + name;
            byte[] original;
            try (var input = service.getResourceAsStream(target.replace('.', '/') + ".class")) {
                original = input.readAllBytes();
            }
            var before = node(original);
            var after = node(transformer.transformClassBytes(target, target, original));
            var changed = switch (name) {
                case "ParachuteState" -> java.util.Set.of("equipped", "deployed", "toggle", "set", "applyClientState");
                case "ParachuteItem" -> java.util.Set.of("use");
                default -> java.util.Set.of("attach");
            };
            for (var method : before.methods) {
                var actual = after.methods.stream().filter(m -> m.name.equals(method.name) && m.desc.equals(method.desc)).findFirst().orElseThrow();
                if (changed.contains(method.name)) {
                    assertNotEquals(body(method), body(actual), target + "." + method.name + " guard missing");
                    assertEquals(1, java.util.Arrays.stream(actual.instructions.toArray())
                            .filter(i -> i instanceof MethodInsnNode call && call.name.contains("skyweave$")).count(),
                            "exactly one native entry guard per changed method");
                } else assertEquals(body(method), body(actual), "unrelated native method changed: " + method.name);
            }
        }
        System.out.println("PASS: " + side + " exact wingsuit-policy transformations; unrelated roll/data/recovery methods unchanged");
    }

    private static ClassNode node(byte[] bytes) {
        var node = new ClassNode();
        // The isolated service recomputes common-supertype frames without the native launch hierarchy.
        // Compare executable instructions here; the native server controls verify actual loadability.
        new ClassReader(bytes).accept(node, ClassReader.SKIP_FRAMES);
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
