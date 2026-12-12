/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.inventory;

import design.inherent.skyweavecompat.rendering.TestMixinService;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.service.MixinService;
import static org.junit.jupiter.api.Assertions.*;

/** Real pinned class transformations; native state and recovery are separate fixtures. */
public final class RefurbishedTransformProbe {
    public static void main(String[] args) throws Exception {
        MixinBootstrap.init();
        MixinEnvironment.getDefaultEnvironment().setSide(MixinEnvironment.Side.valueOf(args[0]));
        var service = (TestMixinService) MixinService.getService();
        var transformer = service.transformer();
        MixinEnvironment.getCurrentEnvironment().setActiveTransformer(transformer);
        Mixins.addConfiguration("refurbished-policy-test.mixins.json");
        var targets = Map.of(
            "net.minecraft.world.item.ItemStack", Set.of("useOn", "use", "finishUsingItem"),
            "net.minecraft.world.item.BlockItem", Set.of("place"),
            "net.minecraft.world.level.chunk.LevelChunk$BoundTickingBlockEntity", Set.of("tick"),
            "com.mrcrayfish.furniture.refurbished.electricity.ElectricityTicker", Set.of("addElectricityNode", "earlyTick", "tick"),
            "com.mrcrayfish.furniture.refurbished.electricity.LinkManager", Set.of("onNodeInteract", "onPlayerTick"));
        for (var entry : targets.entrySet()) {
            String target = entry.getKey();
            byte[] original;
            try (var input = service.getResourceAsStream(target.replace('.', '/') + ".class")) {
                assertNotNull(input, target); original = input.readAllBytes();
            }
            var before = node(original);
            var after = node(transformer.transformClassBytes(target, target, original));
            for (String method : entry.getValue()) {
                assertTrue(after.methods.stream().filter(m -> m.name.equals(method)).anyMatch(m ->
                    java.util.Arrays.stream(m.instructions.toArray()).anyMatch(i -> i instanceof MethodInsnNode call
                        && call.name.contains("skyweave$"))), target + "." + method + " missing injection");
            }
            assertEquals(before.fields.stream().map(f -> f.name + f.desc).toList(),
                after.fields.stream().map(f -> f.name + f.desc).toList(), "No persistent state changes: " + target);
            for (var method : before.methods) {
                if (entry.getValue().contains(method.name)) continue;
                var actual = after.methods.stream().filter(m -> m.name.equals(method.name) && m.desc.equals(method.desc)).findFirst().orElseThrow();
                assertEquals(calls(method), calls(actual), target + "." + method.name + " changed unrelated native calls");
            }
        }
        System.out.println("PASS " + args[0] + ": five actual target classes transformed; unrelated native methods and stored fields preserved");
    }
    private static ClassNode node(byte[] bytes) {
        var node = new ClassNode(); new ClassReader(bytes).accept(node, ClassReader.SKIP_FRAMES); return node;
    }
    private static java.util.List<String> calls(org.objectweb.asm.tree.MethodNode method) {
        return java.util.Arrays.stream(method.instructions.toArray()).filter(i -> i instanceof MethodInsnNode)
            .map(i -> { var c = (MethodInsnNode)i; return c.owner + "." + c.name + c.desc; }).toList();
    }
}
