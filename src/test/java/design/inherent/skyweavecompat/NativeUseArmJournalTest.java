package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.client.NativeItemPose;
import design.inherent.skyweavecompat.client.NativeUseArmPolicy;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.junit.jupiter.api.Test;
import punchymoves.client.render.ForeignPoseJournal;
import static org.junit.jupiter.api.Assertions.*;

class NativeUseArmJournalTest {
    private static ModelPart part() { return new ModelPart(List.of(),Map.of()); }
    private static HumanoidModel<LivingEntity> model() {
        var children=new HashMap<String,ModelPart>();
        for(var name:List.of("head","hat","body","right_arm","left_arm","right_leg","left_leg"))children.put(name,part());
        return new HumanoidModel<>(new ModelPart(List.of(),children));
    }

    @Test void onlyActualHornOrBlockingUseOwnsItsPhysicalArm() {
        for(var pose:ArmPose.values())for(var main:HumanoidArm.values())for(var hand:InteractionHand.values())for(var arm:HumanoidArm.values()) {
            boolean expected=(pose==ArmPose.BLOCK||pose==ArmPose.TOOT_HORN)
                    &&arm==(hand==InteractionHand.MAIN_HAND?main:main.getOpposite());
            assertEquals(expected,NativeUseArmPolicy.activeUse(pose,true,main,hand,arm));
            assertFalse(NativeUseArmPolicy.activeUse(pose,false,main,hand,arm));
        }
        assertFalse(NativeUseArmPolicy.activeUse(ArmPose.BLOCK,true,HumanoidArm.RIGHT,null,HumanoidArm.RIGHT));
    }

    @Test void actualNativeCallbacksLoseUnclassifiedRotationsButJournalThemWithoutTakingPivotsOrOtherArms() throws Exception {
        for(var pose:List.of(ArmPose.BLOCK,ArmPose.TOOT_HORN,ArmPose.THROW_SPEAR))for(var side:HumanoidArm.values()) {
            var model=model();model.head.xRot=.15f;model.head.yRot=.22f;
            model.rightArmPose=model.leftArmPose=pose;
            var arm=side==HumanoidArm.RIGHT?model.rightArm:model.leftArm;
            var other=side==HumanoidArm.RIGHT?model.leftArm:model.rightArm;
            var nativeCall=HumanoidModel.class.getDeclaredMethod(side==HumanoidArm.RIGHT?"poseRightArm":"poseLeftArm",LivingEntity.class);nativeCall.setAccessible(true);
            arm.xRot=.4f;arm.yRot=.2f;arm.zRot=.3f;
            ForeignPoseJournal.beginFrame(model);ForeignPoseJournal.beginCall(model,List.of(arm));
            nativeCall.invoke(model,(Object)null);float nativeX=arm.xRot,nativeY=arm.yRot;
            ForeignPoseJournal.completedVanilla(model);ForeignPoseJournal.endCall(true);
            ForeignPoseJournal.rebase(model,()->{arm.xRot=.9f;arm.yRot=1.2f;});
            assertEquals(.9f,arm.xRot);assertEquals(1.2f,arm.yRot);
            assertNotEquals(nativeX,arm.xRot);
            arm.xRot=.4f;arm.yRot=.2f;arm.zRot=.3f;var calls=new AtomicInteger();
            ForeignPoseJournal.beginFrame(model);ForeignPoseJournal.beginCall(model,List.of(arm));
            NativeItemPose.preserve(model,arm,()->{calls.incrementAndGet();try{nativeCall.invoke(model,(Object)null);}catch(ReflectiveOperationException failure){throw new AssertionError(failure);}});
            ForeignPoseJournal.completedVanilla(model);ForeignPoseJournal.endCall(true);
            ForeignPoseJournal.rebase(model,()->{arm.xRot=.9f;arm.yRot=1.2f;arm.zRot=.7f;arm.x=12;arm.y=13;arm.z=14;arm.xScale=1.4f;other.xRot=.8f;});
            assertEquals(1,calls.get());assertEquals(nativeX,arm.xRot);assertEquals(nativeY,arm.yRot);
            assertEquals(.7f,arm.zRot);assertEquals(12,arm.x);assertEquals(13,arm.y);assertEquals(14,arm.z);assertEquals(1.4f,arm.xScale);assertEquals(.8f,other.xRot);
        }
    }
}
