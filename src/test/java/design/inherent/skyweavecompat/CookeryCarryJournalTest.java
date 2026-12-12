package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.client.NativeItemPose;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.junit.jupiter.api.Test;
import punchymoves.client.render.ForeignPoseJournal;
import static org.junit.jupiter.api.Assertions.*;

/** Invoke the pinned provider callback and native journal rather than replacing either. */
class CookeryCarryJournalTest {
    private static ModelPart part() { return new ModelPart(List.of(), Map.of()); }
    @Test void bothNativeAsymmetricCallbacksSurviveRebaseWithoutOwningOtherChannels() throws Exception {
        var children = new HashMap<String, ModelPart>();
        for (String name : List.of("head", "hat", "body", "right_arm", "left_arm", "right_leg", "left_leg")) children.put(name, part());
        var model = new HumanoidModel<LivingEntity>(new ModelPart(List.of(), children));
        var callback = Class.forName("com.github.ysbbbbbb.kaleidoscopecookery.client.animation.CustomArmPose")
                .getDeclaredMethod("lambda$static$0", HumanoidModel.class, LivingEntity.class, HumanoidArm.class);
        callback.setAccessible(true);
        float rightX = 0, leftX = 0;
        for (var side : HumanoidArm.values()) {
            var arm = side == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
            var other = side == HumanoidArm.RIGHT ? model.leftArm : model.rightArm;
            arm.xRot = arm.zRot = 0;
            ForeignPoseJournal.beginFrame(model); ForeignPoseJournal.beginCall(model, List.of(arm));
            callback.invoke(null, model, null, side); float nativeX = arm.xRot, nativeZ = arm.zRot;
            ForeignPoseJournal.completedVanilla(model); ForeignPoseJournal.endCall(true);
            ForeignPoseJournal.rebase(model, () -> { arm.xRot = 0; arm.zRot = 0; });
            assertEquals(0, arm.xRot); assertEquals(0, arm.zRot);
            if (side == HumanoidArm.RIGHT) rightX = nativeX; else leftX = nativeX;
            var calls = new AtomicInteger();
            ForeignPoseJournal.beginFrame(model); ForeignPoseJournal.beginCall(model, List.of(arm));
            NativeItemPose.preserve(model, arm, () -> {
                calls.incrementAndGet();
                try { callback.invoke(null, model, null, side); }
                catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
            });
            ForeignPoseJournal.completedVanilla(model); ForeignPoseJournal.endCall(true);
            ForeignPoseJournal.rebase(model, () -> { arm.xRot = 0; arm.zRot = 0; arm.yRot = .3f; arm.x = 2; other.xRot = .7f; });
            assertEquals(1, calls.get()); assertEquals(nativeX, arm.xRot); assertEquals(nativeZ, arm.zRot);
            assertEquals(.3f, arm.yRot); assertEquals(2, arm.x); assertEquals(.7f, other.xRot);
        }
        assertNotEquals(rightX, leftX, "Preserve the native provider's asymmetry");
    }
}
