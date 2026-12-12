package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.client.NativeItemPose;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.model.geom.ModelPart;
import org.junit.jupiter.api.Test;
import punchymoves.client.render.ForeignPoseJournal;
import static org.junit.jupiter.api.Assertions.*;

/** Exercise the pinned native journal, not a replacement implementation. */
class TavernShakerJournalTest {
    private static ModelPart part() { return new ModelPart(List.of(), Map.of()); }
    @Test void originalVanillaBoundaryDropsCustomCallbackButBridgeRetainsItsChangedChannels() {
        var model = new Object(); var arm = part(); var otherArm = part();
        ForeignPoseJournal.beginFrame(model); ForeignPoseJournal.beginCall(model, List.of(arm));
        arm.xRot = 4.3f; arm.zRot = -.157f;
        ForeignPoseJournal.completedVanilla(model); ForeignPoseJournal.endCall(true);
        ForeignPoseJournal.rebase(model, () -> { arm.xRot = 0; arm.zRot = 0; });
        assertEquals(0, arm.xRot); assertEquals(0, arm.zRot);
        var calls = new AtomicInteger();
        ForeignPoseJournal.beginFrame(model); ForeignPoseJournal.beginCall(model, List.of(arm));
        NativeItemPose.preserve(model, arm, () -> { calls.incrementAndGet(); arm.xRot = 4.3f; arm.zRot = -.157f; });
        ForeignPoseJournal.completedVanilla(model); ForeignPoseJournal.endCall(true);
        ForeignPoseJournal.rebase(model, () -> { arm.xRot = 0; arm.zRot = 0; arm.yRot = .25f; arm.x = 2; otherArm.xRot = .75f; });
        assertEquals(1, calls.get()); assertEquals(4.3f, arm.xRot); assertEquals(-.157f, arm.zRot);
        assertEquals(.25f, arm.yRot); assertEquals(2, arm.x); assertEquals(.75f, otherArm.xRot);
    }
    @Test void failedCallbackPropagatesOnceAndLeavesTheNativeCallStackBalanced() {
        var model = new Object(); var arm = part(); var failure = new IllegalStateException("native callback failure"); var calls = new AtomicInteger();
        ForeignPoseJournal.beginFrame(model);
        assertSame(failure, assertThrows(IllegalStateException.class, () -> NativeItemPose.preserve(model, arm, () -> { calls.incrementAndGet(); arm.xRot = 3; throw failure; })));
        ForeignPoseJournal.rebase(model, () -> arm.xRot = 0); assertEquals(0, arm.xRot); assertEquals(1, calls.get());
        NativeItemPose.preserve(model, arm, () -> arm.xRot = 2); ForeignPoseJournal.rebase(model, () -> arm.xRot = 0); assertEquals(2, arm.xRot);
    }
    @Test void nextFrameAndSecondRebaseDoNotReuseAnOldPose() {
        var model = new Object(); var arm = part();
        ForeignPoseJournal.beginFrame(model); NativeItemPose.preserve(model, arm, () -> arm.xRot = 3);
        ForeignPoseJournal.beginFrame(model); ForeignPoseJournal.rebase(model, () -> arm.xRot = 1); assertEquals(1, arm.xRot);
        NativeItemPose.preserve(model, arm, () -> arm.xRot = 2); ForeignPoseJournal.rebase(model, () -> arm.xRot = 0); assertEquals(2, arm.xRot);
        ForeignPoseJournal.rebase(model, () -> arm.xRot = .5f); assertEquals(.5f, arm.xRot);
    }
}
