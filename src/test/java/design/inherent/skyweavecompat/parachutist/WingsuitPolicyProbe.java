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
        var service = (TestMixinService) MixinService.getService();
        var transformer = service.transformer();
        MixinEnvironment.getCurrentEnvironment().setActiveTransformer(transformer);
        com.llamalad7.mixinextras.MixinExtrasBootstrap.init();
        Mixins.addConfiguration("parachutist-wingsuit-test.mixins.json");
        var targets = new java.util.ArrayList<>(java.util.List.of("ParachuteState", "ParachuteItem", "WingsuitRig", "WingsuitItem", "Parachutist", "WingsuitState", "CuriosCompat$1", "CuriosCompat$2"));
        if (side == MixinEnvironment.Side.CLIENT) { targets.add("client.ParachutistClient"); targets.add("client.ParachuteLayer"); }
        targets.add("net.neoforged.neoforge.common.CommonHooks");
        for (var name : targets) {
            String target = name.startsWith("net.") ? name : "com.diggydwarff.parachutist." + name;
            byte[] original;
            try (var input = service.getResourceAsStream(target.replace('.', '/') + ".class")) {
                original = input.readAllBytes();
            }
            var before = node(original);
            if (name.equals("client.ParachuteLayer")) {
                var nativeRender = before.methods.stream().filter(m -> m.name.equals("render")
                        && m.desc.contains("AbstractClientPlayer")).findFirst().orElseThrow();
                assertEquals(Integer.parseInt(args[1]), java.util.Arrays.stream(nativeRender.instructions.toArray())
                        .filter(i -> i instanceof MethodInsnNode call && call.owner.equals("net/minecraft/client/model/geom/ModelPart")
                                && call.name.equals("render") && call.desc.endsWith("VertexConsumer;II)V")).count(),
                        "the original native renderer must match the selected legacy/successor control");
            }
            var after = node(transformer.transformClassBytes(target, target, original));
            var changed = switch (name) {
                case "ParachuteState" -> java.util.Set.of("equipped", "set", "invalidEnvironment");
                case "ParachuteItem" -> java.util.Set.of("use", "getName", "appendHoverText");
                case "WingsuitRig" -> java.util.Set.of("tooltip");
                case "WingsuitItem" -> java.util.Set.of("use", "canElytraFly");
                case "WingsuitState" -> java.util.Set.of("canFly", "equipped");
                case "CuriosCompat$1" -> java.util.Set.of("canEquip", "canEquipFromUse");
                case "CuriosCompat$2" -> java.util.Set.of("canEquipFromUse");
                case "net.neoforged.neoforge.common.CommonHooks" -> java.util.Set.of("onItemRightClick", "onRightClickBlock", "onInteractEntity", "onInteractEntityAt");
                case "Parachutist" -> java.util.Set.<String>of();
                case "client.ParachutistClient" -> java.util.Set.of("mouse");
                case "client.ParachuteLayer" -> java.util.Set.of("render");
                default -> throw new AssertionError(name);
            };
            for (var method : before.methods) {
                var actual = after.methods.stream().filter(m -> m.name.equals(method.name) && m.desc.equals(method.desc)).findFirst().orElseThrow();
                if (changed.contains(method.name) && (!name.equals("client.ParachuteLayer") || method.desc.contains("AbstractClientPlayer"))
                        && (!method.name.equals("onInteractEntityAt") || method.desc.contains("world/phys/Vec3;"))) {
                    assertNotEquals(body(method), body(actual), target + "." + method.name + " guard missing");
                    int injections = name.equals("net.neoforged.neoforge.common.CommonHooks") ? method.name.equals("onItemRightClick") ? 3 : 1 : name.equals("client.ParachuteLayer") ? 2
                            : name.equals("ParachuteItem") && method.name.equals("appendHoverText") ? 3 : 1;
                    assertEquals(injections, java.util.Arrays.stream(actual.instructions.toArray())
                            .filter(i -> i instanceof MethodInsnNode call && call.name.contains("skyweave$")).count(),
                            "exact pinned native call-site count per changed method");
                    if (name.equals("net.neoforged.neoforge.common.CommonHooks")) {
                        assertEquals(eventCalls(method), eventCalls(actual), "original permission/cancellation dispatch changed");
                        int post = -1, guard = -1;
                        var insns = actual.instructions.toArray();
                        for (int i = 0; i < insns.length; i++) if (insns[i] instanceof MethodInsnNode call) {
                            if (call.name.equals("post")) post = i;
                            if (call.name.contains("skyweave$block") || call.name.contains("skyweave$item")
                                    || call.name.contains("skyweave$entity")) guard = i;
                        }
                        assertTrue(post >= 0 && guard > post, "wing-only skip must follow the complete original event dispatch");
                    }
                } else assertEquals(body(method), body(actual), "unrelated native method changed: " + method.name);
            }
            if (name.equals("ParachuteItem")) {
                assertEquals(1, java.util.Arrays.stream(method(after, "appendHoverText").instructions.toArray())
                        .filter(i -> i instanceof MethodInsnNode call && call.owner.equals("com/diggydwarff/parachutist/FabricData") && call.name.equals("tooltip")).count(),
                        "native fabric tooltip owner must still run once");
            }
            if (name.equals("ParachuteState")) {
                assertEquals(1, after.methods.stream().filter(m -> !m.name.equals("set")
                        && body(m).equals(body(method(before, "set")))).count(),
                        "source wrapper must retain the complete native setter body exactly once");
            }
            if (name.equals("net.neoforged.neoforge.common.CommonHooks")) {
                var nativeUse = method(after, "onItemRightClick");
                var own = java.util.Arrays.stream(nativeUse.instructions.toArray())
                        .filter(i -> i instanceof MethodInsnNode call && call.name.contains("skyweave$"))
                        .map(i -> ((MethodInsnNode)i).name).toList();
                assertEquals(1, own.stream().filter(n -> n.contains("skyweave$captureIncoming")).count());
                assertEquals(1, own.stream().filter(n -> n.contains("skyweave$acceptedBodyUse")).count());
                assertEquals(1, own.stream().filter(n -> n.contains("skyweave$item")).count());
                assertEquals(eventCalls(method(before, "onItemRightClick")), eventCalls(nativeUse),
                        "native post/cancellation/result operations must remain once and in order");
                assertEquals(1, eventCalls(nativeUse).stream().filter(n -> n.contains(".post(")).count());
                assertEquals(before.fields.stream().map(f -> f.name + f.desc + f.access).toList(),
                        after.fields.stream().map(f -> f.name + f.desc + f.access).toList(),
                        "prediction capture must not add persistent state");
            }
            if (name.equals("WingsuitItem") || name.equals("ParachuteItem")) {
                var armorAdmission = method(after, "canEquip");
                assertArrayEquals(new int[]{Opcodes.ICONST_0, Opcodes.IRETURN},
                        java.util.Arrays.stream(armorAdmission.instructions.toArray()).mapToInt(AbstractInsnNode::getOpcode).filter(op -> op >= 0).toArray(),
                        "only this item must refuse vanilla armor admission");
                var inventoryRouting = after.methods.stream().filter(m -> m.name.equals("getEquipmentSlot")
                        && m.desc.equals("(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/EquipmentSlot;")).findFirst().orElseThrow();
                assertArrayEquals(new int[]{Opcodes.GETSTATIC, Opcodes.ARETURN},
                        java.util.Arrays.stream(inventoryRouting.instructions.toArray()).mapToInt(AbstractInsnNode::getOpcode).filter(op -> op >= 0).toArray());
                assertTrue(java.util.Arrays.stream(inventoryRouting.instructions.toArray()).anyMatch(i -> i instanceof FieldInsnNode field
                        && field.owner.equals("net/minecraft/world/entity/EquipmentSlot") && field.name.equals("MAINHAND")));
            }
            if (name.equals("ParachuteState")) {
                java.util.function.Function<MethodNode, java.util.List<String>> nativeCalls = method -> java.util.Arrays.stream(method.instructions.toArray())
                        .filter(i -> i instanceof MethodInsnNode call && !call.name.contains("skyweave$"))
                        .map(i -> { var call = (MethodInsnNode)i; return call.owner + "." + call.name + call.desc; }).toList();
                assertEquals(nativeCalls.apply(method(before, "invalidEnvironment")), nativeCalls.apply(method(after, "invalidEnvironment")),
                        "native environmental checks must remain once and in order before climbing exclusion");
            }
        }
        System.out.println("PASS: " + side + " exact equipment-policy transformations; native setter body/rig creation/key registration/roll/data preserved");
    }

    private static ClassNode node(byte[] bytes) {
        var node = new ClassNode();
        // The isolated service recomputes common-supertype frames without the native launch hierarchy.
        // Compare executable instructions here; the native server controls verify actual loadability.
        new ClassReader(bytes).accept(node, ClassReader.SKIP_FRAMES);
        return node;
    }
    private static java.util.List<String> eventCalls(MethodNode method) {
        return java.util.Arrays.stream(method.instructions.toArray())
                .filter(i -> i instanceof MethodInsnNode call && java.util.Set.of("post", "isCanceled", "getCancellationResult").contains(call.name))
                .map(i -> { var call = (MethodInsnNode)i; return call.owner + "." + call.name + call.desc; }).toList();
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
