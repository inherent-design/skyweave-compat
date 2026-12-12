package design.inherent.skyweavecompat;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import static org.junit.jupiter.api.Assertions.*;

class AerialPoseTargetContractTest {
    private static ClassNode read(String owner) throws Exception {
        try(var input=AerialPoseTargetContractTest.class.getClassLoader().getResourceAsStream(owner+".class")) {
            assertNotNull(input,"Missing pinned target bytes "+owner);
            var node=new ClassNode();new ClassReader(input).accept(node,0);return node;
        }
    }
    private static void singleCall(String owner,String method,String desc,String target,String name,String targetDesc)throws Exception {
        var methods=read(owner).methods.stream().filter(m->m.name.equals(method)&&(desc==null||m.desc.equals(desc))).toList();
        assertEquals(1,methods.size(),owner+"."+method+" descriptor changed");
        int calls=0;
        for(var insn:methods.getFirst().instructions)
            if(insn instanceof MethodInsnNode c&&c.owner.equals(target)&&c.name.equals(name)&&c.desc.equals(targetDesc))calls++;
        assertEquals(1,calls,owner+"."+method+" native invocation changed");
    }
    @Test void exactNativeInvocationBoundariesExistWithoutLoadingForeignGameClasses()throws Exception {
        singleCall("punchymoves/client/PlayerAnimationEngine","updateExternalLocomotion",null,
                "punchymoves/client/animation/ExternalLocomotionControl","update","(ZIZZZ)Z");
        singleCall("net/minecraft/client/model/HumanoidModel","setupAnim","(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
                "net/minecraft/world/entity/LivingEntity","getFallFlyingTicks","()I");
    }
}
