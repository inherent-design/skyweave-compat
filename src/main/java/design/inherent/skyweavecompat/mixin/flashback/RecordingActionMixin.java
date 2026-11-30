package design.inherent.skyweavecompat.mixin.flashback;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.moulberry.flashback.action.Action;
import com.moulberry.flashback.action.ActionNextTick;
import design.inherent.skyweavecompat.client.flashback.RecordingFailure;
import design.inherent.skyweavecompat.client.flashback.RecordingActionBuffer;
import design.inherent.skyweavecompat.client.flashback.RecordingActionState;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Native framing and payload are staged together, preserving bridge action writers. */
@Pseudo
@Mixin(targets = "com.moulberry.flashback.io.ReplayWriter", remap = false)
public abstract class RecordingActionMixin implements RecordingActionState {
    @Shadow private RegistryFriendlyByteBuf dataBuffer;
    @Shadow private Action writingAction;
    @Shadow private int actionSizeWriterIndex;
    @Shadow public int state;
    @Unique private RecordingActionBuffer skyweave$action;
    @Unique private Action skyweave$observedAction;
    @Unique private long skyweave$completedTicks;
    @Unique private RecordingFailure.CapturePoint skyweave$failedPoint;
    @Override public void skyweave$beginRecordingTask() { skyweave$failedPoint=null; }
    @Override public boolean skyweave$hasIncompleteAction() { return skyweave$action != null; }
    @Override public RecordingFailure.CapturePoint skyweave$recordingProgress() {
        if (skyweave$failedPoint != null) return skyweave$failedPoint;
        var action=writingAction == null ? skyweave$observedAction : writingAction;
        return new RecordingFailure.CapturePoint(action == null ? "native_task" : "native_action",
                action == null ? null : ((RecordingActionNameAccess)action).skyweave$actionName().toString(),null,Thread.currentThread().getName(),skyweave$completedTicks,state,null);
    }
    @Unique private void skyweave$committed(Action action) {
        if (action == ActionNextTick.INSTANCE && state == 2) skyweave$completedTicks++;
    }

    @WrapMethod(method = "startAction")
    private void skyweave$stageAction(Action action, Operation<Void> original) {
        if (skyweave$action != null || writingAction != null) {
            original.call(action); // Retain the native nested-action refusal.
            return;
        }
        skyweave$failedPoint = null;skyweave$observedAction = action;
        skyweave$action = new RecordingActionBuffer(dataBuffer);
        dataBuffer = skyweave$action.buffer();
        try { original.call(action); }
        catch (RuntimeException | Error failure) {
            skyweave$abortAfterFailure(failure);
            throw failure;
        }
    }

    @WrapMethod(method = "finishAction")
    private void skyweave$commitAction(Action action, Operation<Void> original) {
        if (skyweave$action == null) { original.call(action); return; }
        try {
            original.call(action);
            skyweave$action.commit();
            skyweave$committed(action);
        } catch (RuntimeException | Error failure) {
            skyweave$abortAfterFailure(failure);
            throw failure;
        }
        skyweave$abortRecordingAction();
    }

    @WrapMethod(method = "startAndFinishAction")
    private void skyweave$completeEmptyAction(Action action, Operation<Void> original) {
        if (skyweave$action != null || writingAction != null) { original.call(action); return; }
        skyweave$failedPoint = null;skyweave$observedAction = action;
        skyweave$action = new RecordingActionBuffer(dataBuffer);
        dataBuffer = skyweave$action.buffer();
        try {
            original.call(action);
            skyweave$action.commit();
            skyweave$committed(action);
        } catch (RuntimeException | Error failure) {
            skyweave$abortAfterFailure(failure);
            throw failure;
        }
        skyweave$abortRecordingAction();
    }

    @Unique private void skyweave$abortAfterFailure(Throwable failure) {
        try { skyweave$failedPoint=skyweave$recordingProgress(); }
        catch (RuntimeException | Error observation) { if (observation != failure) failure.addSuppressed(observation); }
        try { skyweave$abortRecordingAction(); }
        catch (RuntimeException | Error cleanup) { failure.addSuppressed(cleanup); }
    }

    @Override public design.inherent.skyweavecompat.client.flashback.RecordingRetainedOutput.Source skyweave$retainedWriterSource() {
        var buffer = skyweave$action == null ? dataBuffer : skyweave$action.committedBuffer();
        return new design.inherent.skyweavecompat.client.flashback.RecordingRetainedOutput.Source(buffer.writerIndex(), state,
                (offset, target, length) -> buffer.getBytes(offset, target, 0, length));
    }

    @Override public boolean skyweave$abortRecordingAction() {
        var action = skyweave$action;
        if (action == null) return false;
        skyweave$action = null;
        skyweave$observedAction = null;
        dataBuffer = action.committedBuffer();
        writingAction = null;
        actionSizeWriterIndex = -1;
        action.close();
        return true;
    }
}
