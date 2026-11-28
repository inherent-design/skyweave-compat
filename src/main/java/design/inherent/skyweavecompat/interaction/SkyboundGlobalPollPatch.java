/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.interaction;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Replace only the two original callbacks after the upstream tick handler has been merged. */
public final class SkyboundGlobalPollPatch {
    private static final String TARGET="net/minecraft/client/Minecraft";
    private static final String SOURCE="com.yyon.grapplinghook.mixin.client.ClientHookMixin";
    private static final String OBSERVER="com/yyon/grapplinghook/content/item/type/IGlobalKeyObserver";
    private static final String CALLBACK="(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;L"+OBSERVER+"$Keys;Z)V";
    private static final String WRAPPER="(L"+OBSERVER+";"+CALLBACK.substring(1);
    private static final String OWNER="design/inherent/skyweavecompat/client/input/SkyboundSharedUse";
    private SkyboundGlobalPollPatch(){}

    public static void apply(ClassNode target){
        if(!TARGET.equals(target.name))throw new IllegalArgumentException("Unexpected Skybound shared Use target");
        var handlers=target.methods.stream().filter(SkyboundGlobalPollPatch::handler).toList();
        if(handlers.size()!=1)throw changed("expected one merged native tick handler");
        var calls=new ArrayList<MethodInsnNode>();int down=0,up=0;
        for(var instruction:handlers.getFirst().instructions){
            if(!(instruction instanceof MethodInsnNode call) || !OBSERVER.equals(call.owner) || !CALLBACK.equals(call.desc))continue;
            if(!call.name.equals("onCustomKeyDown") && !call.name.equals("onCustomKeyUp"))continue;
            if(call.getOpcode()!=Opcodes.INVOKEINTERFACE || !call.itf)throw changed("native observer invocation changed");
            if(call.name.equals("onCustomKeyDown"))down++;else up++;calls.add(call);
        }
        if(down!=1 || up!=1)throw changed("expected one native key-down and key-up call");
        // Validate the complete boundary before changing either call. Operand and result shapes stay identical.
        for(var call:calls){call.name=call.name.equals("onCustomKeyDown")?"nativePollDown":"nativePollUp";call.owner=OWNER;call.desc=WRAPPER;call.itf=false;call.setOpcode(Opcodes.INVOKESTATIC);}
    }
    private static boolean handler(MethodNode method){
        return method.name.startsWith("handler$") && method.name.endsWith("$clientTickHook")
                && method.desc.equals("(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V")
                && (origin(method.visibleAnnotations) || origin(method.invisibleAnnotations));
    }
    private static boolean origin(List<AnnotationNode> annotations){
        if(annotations==null)return false;
        for(var annotation:annotations){
            if(!annotation.desc.equals("Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;") || annotation.values==null)continue;
            for(int i=0;i+1<annotation.values.size();i+=2)if(annotation.values.get(i).equals("mixin") && SOURCE.equals(annotation.values.get(i+1)))return true;
        }
        return false;
    }
    private static IllegalStateException changed(String detail){return new IllegalStateException("Skybound 1.1 shared Use poll boundary changed: "+detail+". Review the adapter or disable grapplemod.shared_use in config/skyweave/skyweave_compat-features.properties.");}
}
