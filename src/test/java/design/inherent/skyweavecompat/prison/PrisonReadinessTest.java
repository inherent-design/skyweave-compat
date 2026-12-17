package design.inherent.skyweavecompat.prison;

import static org.junit.jupiter.api.Assertions.*;
import design.inherent.skyweavecompat.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.*;

class PrisonReadinessTest {
    private static final PrisonReadiness.Target TARGET=new PrisonReadiness.Target("com/simibubi/create/api/contraption/BlockMovementChecks","isMovementAllowed",
            "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z",true);
    @Test void missingOrChangedTargetDisablesOnlyItsGuardAndPreservesInstalledMetadata() {
        var selected=selection(true,FeatureSelection.dependencies(Feature.PRISON_CREATE_PROTECTION));
        assertTrue(selected.enabled(Feature.MAIN_MENU_IDENTITY));
        var ready=PrisonReadiness.prepare(selected,(provider,owner)->bytes(TARGET,Opcodes.ACC_PUBLIC|Opcodes.ACC_STATIC));
        assertTrue(ready.enabled(Feature.PRISON_CREATE_PROTECTION));assertEquals(selected.installed(),ready.installed());
        var refused=PrisonReadiness.prepare(selected,(provider,owner)->new byte[]{1,2,3});
        assertFalse(refused.enabled(Feature.PRISON_CREATE_PROTECTION));assertTrue(refused.enabled(Feature.MAIN_MENU_IDENTITY));
        assertEquals(selected.installed(),refused.installed());assertTrue(refused.inactive().get(Feature.PRISON_CREATE_PROTECTION).contains("before target loading"));
        assertEquals(FeatureSelection.InactiveKind.INCOMPATIBLE,refused.reasons().get(Feature.PRISON_CREATE_PROTECTION).kind());
    }
    @Test void disabledAbsentAndUnsupportedUnitsReadNoForeignBytecode() {
        var count=new AtomicInteger();PrisonReadiness.Bytes reader=(provider,owner)->{count.incrementAndGet();throw new java.io.IOException("unexpected read");};
        var supported=new HashMap<>(FeatureSelection.dependencies(Feature.PRISON_CREATE_PROTECTION));
        PrisonReadiness.prepare(selection(false,supported),reader);
        var missing=new HashMap<>(supported);missing.remove("create");PrisonReadiness.prepare(selection(true,missing),reader);
        supported.put("create","6.1.0");PrisonReadiness.prepare(selection(true,supported),reader);
        assertEquals(0,count.get());
    }
    @Test void publicStaticShapeAndMemberKindMustAgree() {
        assertTrue(PrisonReadiness.matches(bytes(TARGET,Opcodes.ACC_PUBLIC|Opcodes.ACC_STATIC),TARGET));
        assertFalse(PrisonReadiness.matches(bytes(TARGET,Opcodes.ACC_PRIVATE|Opcodes.ACC_STATIC),TARGET));
        assertFalse(PrisonReadiness.matches(bytes(TARGET,Opcodes.ACC_PUBLIC),TARGET));
        assertFalse(PrisonReadiness.matches(new byte[262145],TARGET));
        var field=new PrisonReadiness.Target("test/State","NO_BLOCKS","Ltest/State;",true,true);
        assertTrue(PrisonReadiness.matches(bytes(field,Opcodes.ACC_PUBLIC|Opcodes.ACC_STATIC),field));
        assertFalse(PrisonReadiness.matches(bytes(field,Opcodes.ACC_PUBLIC),field));
    }
    private static FeatureSelection selection(boolean enabled,Map<String,String> installed) {
        var settings=new EnumMap<Feature,Boolean>(Feature.class);for(var feature:Feature.values())settings.put(feature,false);
        settings.put(Feature.MAIN_MENU_IDENTITY,true);settings.put(Feature.PRISON_CREATE_PROTECTION,enabled);
        return FeatureSelection.select(new FeatureSettings(settings),installed,true);
    }
    /** Metadata fixtures are never defined as classes or used as evidence of provider behavior. */
    private static byte[] bytes(PrisonReadiness.Target target,int access) {
        var writer=new ClassWriter(0);writer.visit(Opcodes.V21,Opcodes.ACC_PUBLIC,target.owner(),null,"java/lang/Object",null);
        if(target.field())writer.visitField(access,target.name(),target.descriptor(),null,null).visitEnd();
        else writer.visitMethod(access|Opcodes.ACC_NATIVE,target.name(),target.descriptor(),null,null).visitEnd();
        writer.visitEnd();return writer.toByteArray();
    }
}
