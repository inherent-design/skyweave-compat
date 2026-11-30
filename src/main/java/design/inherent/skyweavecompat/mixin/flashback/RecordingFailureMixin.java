package design.inherent.skyweavecompat.mixin.flashback;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.io.AsyncReplaySaver;
import com.moulberry.flashback.record.FlashbackMeta;
import design.inherent.skyweavecompat.client.flashback.*;
import java.nio.file.Path;
import java.util.function.Consumer;
import net.minecraft.core.RegistryAccess;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.*;

@Pseudo
@Mixin(targets = "com.moulberry.flashback.record.Recorder", remap = false)
public abstract class RecordingFailureMixin implements RecordingFailureState {
    @Shadow @Final private AsyncReplaySaver asyncReplaySaver;
    @Shadow private volatile boolean closeForWriting;
    @Shadow @Final private FlashbackMeta metadata;
    @Shadow private int writtenTicks;
    @Unique private volatile Integer skyweave$lastClientQueuedTicks;
    @Unique private final RecordingFailureSlot skyweave$failure = new RecordingFailureSlot();
    @Override public RecordingFailure skyweave$recordingFailure() { return skyweave$failure.get(); }
    @Override public RecordingFailure skyweave$failRecording(String operation, RuntimeException cause) {
        var saver = (RecordingSaverState)asyncReplaySaver;
        var failure = skyweave$failure.record(() -> {
            var point=saver.skyweave$failedTaskPoint();
            if (point == null) point=new RecordingFailure.CapturePoint(cause instanceof RecordingAdmission.Refused ? "admission" : "recorder",null,null,Thread.currentThread().getName(),null,null,null);
            return new RecordingFailure(operation,saver.skyweave$recordingFolder(),cause,point.clientObservation(skyweave$lastClientQueuedTicks));
        });
        failure.attachRetainedOutput(saver.skyweave$retainedOutput());
        // No GUI, file report, or active-recorder mutation on transport threads.
        try { saver.skyweave$requestFailedStop(); }
        catch (RuntimeException stopping) { if (stopping != cause) failure.addSuppressed(stopping); }
        var client = Minecraft.getInstance();
        if (client.isSameThread()) skyweave$handleFailure(failure);
        else if (skyweave$failure.schedule(failure)) {
            com.mojang.logging.LogUtils.getLogger().error("Recording failure awaiting client handling", failure);
            client.execute(() -> skyweave$handleFailure(failure));
        }
        return failure;
    }
    @Unique private void skyweave$handleFailure(RecordingFailure failure) {
        if (!Minecraft.getInstance().isSameThread()) throw new IllegalStateException("Recording failure handling requires the client owner");
        if (!skyweave$failure.beginHandling(failure)) return;
        var saver = (RecordingSaverState)asyncReplaySaver;
        closeForWriting = true;
        if ((Object)Flashback.RECORDER == this) Flashback.RECORDER = null;
        try { saver.skyweave$requestFailedStop(); }
        catch (RuntimeException stopping) { failure.addSuppressed(stopping); }
        // The actual worker may still be draining. The client remains usable;
        // status refresh observes retirement without joining on the GUI thread.
        try { saver.skyweave$retainedOutput().ownerMetadata(metadata.toJson().toString()); }
        catch (RuntimeException captureFailure) {
            saver.skyweave$retainedOutput().ownerMetadataFailure(captureFailure);
            failure.addSuppressed(captureFailure);
        }
        RecordingFailures.publish(failure, saver);
    }
    @Unique private boolean skyweave$alreadyFailed() {
        var failure = skyweave$failure.get();
        if (failure == null) return false;
        if (Minecraft.getInstance().isSameThread()) skyweave$handleFailure(failure);
        return true;
    }
    @WrapMethod(method = "endTick")
    private void skyweave$containTick(boolean close, Operation<Void> original) {
        if (skyweave$alreadyFailed()) return;
        try { original.call(close);skyweave$lastClientQueuedTicks=writtenTicks < 0 ? null : writtenTicks; }
        catch (RuntimeException failure) { skyweave$lastClientQueuedTicks=writtenTicks < 0 ? null : writtenTicks;skyweave$failRecording("tick", failure); }
    }
    @WrapMethod(method = "setRegistryAccess")
    private void skyweave$containRegistry(RegistryAccess registries, Operation<Void> original) {
        if (skyweave$alreadyFailed()) return;
        try { original.call(registries); }
        catch (RuntimeException failure) {
            if (!RecordingAdmission.isNormalCloseRefusal(closeForWriting, failure)) skyweave$failRecording("registry", failure);
        }
    }
    @WrapMethod(method = "submitCustomTask")
    private void skyweave$containCustomTask(Consumer<?> task, Operation<Void> original) {
        if (skyweave$alreadyFailed()) return;
        try { original.call(task); }
        catch (RuntimeException failure) {
            if (!RecordingAdmission.isNormalCloseRefusal(closeForWriting, failure)) skyweave$failRecording("custom_task", failure);
        }
    }
    @WrapMethod(method = "readyToWrite")
    private boolean skyweave$failedRecorderIsNotReady(Operation<Boolean> original) {
        return skyweave$failure.get() == null && original.call();
    }
    @WrapMethod(method = "finish")
    private Path skyweave$refuseFailedOutput(Operation<Path> original) {
        if (skyweave$alreadyFailed()) throw skyweave$failure.get();
        try { return original.call(); }
        catch (RuntimeException failure) { throw skyweave$failRecording("finish", failure); }
    }
}
