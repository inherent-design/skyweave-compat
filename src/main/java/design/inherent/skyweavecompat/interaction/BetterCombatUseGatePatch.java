/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.interaction;

import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

/** Preserve the windup/cancel logic and substitute only the originating item-use charge read. */
public final class BetterCombatUseGatePatch {
    private static final String SOURCE = "net.bettercombat.mixin.client.MinecraftClientInject";
    private static final String HELPER = "design/inherent/skyweavecompat/client/input/BetterCombatMiningUse";
    private BetterCombatUseGatePatch() {}
    public static void apply(ClassNode target) {
        if (!target.name.equals("net/minecraft/client/Minecraft")) throw changed("unexpected target");
        var handlers = target.methods.stream().filter(m -> m.desc.equals("(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V")
                && (m.name.equals("pre_doItemUse") || m.name.endsWith("$pre_doItemUse"))
                && (origin(m.visibleAnnotations) || origin(m.invisibleAnnotations))).toList();
        if (handlers.size() != 1) throw changed("expected one originating item-use callback");
        var calls = new java.util.ArrayList<MethodInsnNode>();
        for (var insn : handlers.getFirst().instructions)
            if (insn instanceof MethodInsnNode call && call.owner.equals("net/minecraft/client/player/LocalPlayer")
                    && call.name.equals("getAttackStrengthScale") && call.desc.equals("(F)F")) calls.add(call);
        if (calls.size() != 1 || calls.getFirst().getOpcode() != Opcodes.INVOKEVIRTUAL || calls.getFirst().itf)
            throw changed("expected one native charge read");
        var call = calls.getFirst();
        call.setOpcode(Opcodes.INVOKESTATIC); call.owner = HELPER; call.name = "itemUseCharge";
        call.desc = "(Lnet/minecraft/client/player/LocalPlayer;F)F"; call.itf = false;
        handlers.getFirst().instructions.insert(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "observeSource", "()V", false));
    }
    private static boolean origin(List<AnnotationNode> annotations) {
        if (annotations == null) return false;
        for (var a : annotations) if (a.desc.equals("Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;") && a.values != null)
            for (int i = 0; i + 1 < a.values.size(); i += 2)
                if (a.values.get(i).equals("mixin") && SOURCE.equals(a.values.get(i + 1))) return true;
        return false;
    }
    private static IllegalStateException changed(String detail) {
        return new IllegalStateException("Better Combat 2.4.0 mining item-use boundary changed: " + detail
                + ". Review the adapter or disable bettercombat.mining_item_use in config/skyweave/skyweave_compat-features.properties.");
    }
}
