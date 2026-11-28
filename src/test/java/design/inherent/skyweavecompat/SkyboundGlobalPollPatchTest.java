package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.interaction.SkyboundGlobalPollPatch;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import static org.junit.jupiter.api.Assertions.*;

class SkyboundGlobalPollPatchTest {
    private static final String OBSERVER="com/yyon/grapplinghook/content/item/type/IGlobalKeyObserver";
    private static final String CALLBACK="(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;L"+OBSERVER+"$Keys;Z)V";
    private static MethodInsnNode call(String name){return new MethodInsnNode(Opcodes.INVOKEINTERFACE,OBSERVER,name,CALLBACK,true);}
    private static MethodNode handler(){
        var method=new MethodNode(Opcodes.ACC_PRIVATE,"handler$fixture$clientTickHook","(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V",null,null);
        var origin=new AnnotationNode("Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;");origin.values=new ArrayList<>(List.of("mixin","com.yyon.grapplinghook.mixin.client.ClientHookMixin"));method.visibleAnnotations=new ArrayList<>(List.of(origin));method.instructions.add(call("onCustomKeyDown"));method.instructions.add(call("onCustomKeyUp"));return method;
    }
    private static ClassNode target(){var target=new ClassNode();target.name="net/minecraft/client/Minecraft";target.methods.add(handler());return target;}
    private static void unchanged(ClassNode target){for(var method:target.methods)for(var insn:method.instructions)if(insn instanceof MethodInsnNode call)assertEquals(OBSERVER,call.owner);}

    @Test void replacesOnlyTheQualifiedPollCallsWithStackEquivalentStaticCalls(){
        var target=target();var other=new MethodNode(Opcodes.ACC_PUBLIC,"anotherCaller","()V",null,null);other.instructions.add(call("onCustomKeyDown"));target.methods.add(other);
        SkyboundGlobalPollPatch.apply(target);
        var down=(MethodInsnNode)target.methods.getFirst().instructions.getFirst();var up=(MethodInsnNode)target.methods.getFirst().instructions.getLast();
        assertEquals("nativePollDown",down.name);assertEquals("nativePollUp",up.name);
        for(var call:List.of(down,up)){assertEquals(Opcodes.INVOKESTATIC,call.getOpcode());assertEquals("design/inherent/skyweavecompat/client/input/SkyboundSharedUse",call.owner);assertEquals("(L"+OBSERVER+";"+CALLBACK.substring(1),call.desc);assertFalse(call.itf);}
        assertEquals(OBSERVER,((MethodInsnNode)other.instructions.getFirst()).owner);
    }
    @Test void refusesUnqualifiedOriginWithoutChangingCalls(){
        var target=target();target.methods.getFirst().visibleAnnotations.getFirst().values.set(1,"another.mod.ClientHookMixin");assertThrows(IllegalStateException.class,()->SkyboundGlobalPollPatch.apply(target));unchanged(target);
    }
    @Test void refusesMissingUpBeforeChangingDown(){
        var target=target();target.methods.getFirst().instructions.remove(target.methods.getFirst().instructions.getLast());assertThrows(IllegalStateException.class,()->SkyboundGlobalPollPatch.apply(target));unchanged(target);
    }
    @Test void refusesDuplicateHandlersAtomically(){
        var target=target();target.methods.add(handler());assertThrows(IllegalStateException.class,()->SkyboundGlobalPollPatch.apply(target));unchanged(target);
    }
    @Test void refusesDuplicateCallsAtomically(){
        var target=target();target.methods.getFirst().instructions.add(call("onCustomKeyDown"));assertThrows(IllegalStateException.class,()->SkyboundGlobalPollPatch.apply(target));unchanged(target);
    }
    @Test void refusesChangedInvocationOrTarget(){
        var target=target();((MethodInsnNode)target.methods.getFirst().instructions.getLast()).setOpcode(Opcodes.INVOKEVIRTUAL);assertThrows(IllegalStateException.class,()->SkyboundGlobalPollPatch.apply(target));unchanged(target);
        var wrong=target();wrong.name="another/Target";assertThrows(IllegalArgumentException.class,()->SkyboundGlobalPollPatch.apply(wrong));unchanged(wrong);
    }
}
