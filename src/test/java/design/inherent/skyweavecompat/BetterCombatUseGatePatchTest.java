package design.inherent.skyweavecompat;

import static org.junit.jupiter.api.Assertions.*;
import design.inherent.skyweavecompat.interaction.BetterCombatUseGatePatch;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

class BetterCombatUseGatePatchTest {
    private MethodNode handler(String name, String source, int reads) {
        var m = new MethodNode(); m.name = name;
        m.desc = "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V";
        var a = new AnnotationNode("Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;");
        a.values = new ArrayList<>(java.util.List.of("mixin", source)); m.visibleAnnotations = new ArrayList<>(java.util.List.of(a));
        for (int i = 0; i < reads; i++) m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL,
                "net/minecraft/client/player/LocalPlayer", "getAttackStrengthScale", "(F)F", false));
        m.instructions.add(new InsnNode(Opcodes.RETURN)); return m;
    }
    private ClassNode target() { var c = new ClassNode(); c.name = "net/minecraft/client/Minecraft"; return c; }
    @Test void onlyOneOriginatingReadChangesAndForeignReadersRemainNative() {
        var c = target(); var source = handler("handler$random$pre_doItemUse", "net.bettercombat.mixin.client.MinecraftClientInject", 1);
        var foreign = handler("handler$other$pre_doItemUse", "other.Mod", 1); c.methods.add(source); c.methods.add(foreign);
        var tail = source.instructions.getLast(); BetterCombatUseGatePatch.apply(c);
        var observe = (MethodInsnNode) source.instructions.getFirst();
        assertEquals("observeSource", observe.name); assertEquals("()V", observe.desc);
        assertEquals(Opcodes.INVOKESTATIC, observe.getOpcode());
        var call = (MethodInsnNode) observe.getNext();
        assertEquals(Opcodes.INVOKESTATIC, call.getOpcode()); assertEquals("itemUseCharge", call.name);
        assertEquals("(Lnet/minecraft/client/player/LocalPlayer;F)F", call.desc); assertSame(tail, source.instructions.getLast());
        assertEquals("getAttackStrengthScale", ((MethodInsnNode)foreign.instructions.getFirst()).name);
    }
    @Test void missingDuplicateAndForeignBoundariesRefuseBeforeMutation() {
        for (int count : new int[]{0, 2}) {
            var c = target(); var m = handler("handler$x$pre_doItemUse", "net.bettercombat.mixin.client.MinecraftClientInject", count); c.methods.add(m);
            assertThrows(IllegalStateException.class, () -> BetterCombatUseGatePatch.apply(c));
            for (var insn : m.instructions) if (insn instanceof MethodInsnNode call) assertEquals("getAttackStrengthScale", call.name);
        }
        var c = target(); c.methods.add(handler("handler$x$pre_doItemUse", "foreign.Mod", 1));
        assertThrows(IllegalStateException.class, () -> BetterCombatUseGatePatch.apply(c));
        c.methods.add(handler("handler$a$pre_doItemUse", "net.bettercombat.mixin.client.MinecraftClientInject", 1));
        c.methods.add(handler("handler$b$pre_doItemUse", "net.bettercombat.mixin.client.MinecraftClientInject", 1));
        assertThrows(IllegalStateException.class, () -> BetterCombatUseGatePatch.apply(c));
    }
}
