package design.inherent.skyweavecompat.mixin.flashback;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.moulberry.flashback.io.ReplayWriter;
import design.inherent.skyweavecompat.client.flashback.RecordingAdmission;
import design.inherent.skyweavecompat.client.flashback.RecordingActionState;
import design.inherent.skyweavecompat.client.flashback.RecordingSaverState;
import design.inherent.skyweavecompat.client.flashback.RecordingRetainedOutput;
import design.inherent.skyweavecompat.client.flashback.RecordingFailure;
import net.minecraft.network.RegistryFriendlyByteBuf;
import java.util.function.Consumer;
import java.nio.file.Path;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.moulberry.flashback.io.AsyncReplaySaver", remap = false)
public abstract class RecordingTaskMixin implements RecordingSaverState {
    @Shadow @Final private ArrayBlockingQueue<Consumer<?>> tasks;
    @Shadow @Final private AtomicReference<Throwable> error;
    @Shadow @Final private AtomicBoolean hasStopped;
    @Shadow @Final private AtomicBoolean shouldStop;
    @Shadow @Final private Path recordFolder;
    @Unique private volatile RecordingAdmission<Consumer<?>> skyweave$admission;
    @Unique private volatile RecordingRetainedOutput skyweave$retained;
    @Unique private volatile RecordingFailure.CapturePoint skyweave$failedPoint;
    @Unique private String skyweave$taskChannel,skyweave$taskOutput;
    @Unique private RuntimeException skyweave$packetFailure;
    @Unique private String skyweave$failedPayload;
    @Override public RecordingFailure.CapturePoint skyweave$failedTaskPoint() { return skyweave$failedPoint; }
    @Override public RecordingRetainedOutput skyweave$retainedOutput() {
        var current = skyweave$retained;
        if (current != null) return current;
        synchronized (this) {
            if (skyweave$retained == null) skyweave$retained = new RecordingRetainedOutput(recordFolder);
            return skyweave$retained;
        }
    }
    @Override public Path skyweave$recordingFolder() { return recordFolder; }
    @Override public boolean skyweave$workerRetired() { return skyweave$admission().workerRetired(); }
    @Override public int skyweave$pendingTasks() { return tasks.size(); }
    @Override public void skyweave$requestFailedStop() {
        skyweave$retainedOutput().request();
        skyweave$admission().close();
        shouldStop.set(true);
    }
    @Override public void skyweave$drainFailedRecording() {
        skyweave$admission().finish(() -> shouldStop.set(true), RecordingAdmission.FINISH_NANOS);
    }

    @Unique private RecordingAdmission<Consumer<?>> skyweave$admission() {
        var current = skyweave$admission;
        if (current != null) return current;
        synchronized (this) {
            if (skyweave$admission == null) skyweave$admission = new RecordingAdmission<>(tasks, hasStopped::get, error::get);
            return skyweave$admission;
        }
    }
    @WrapMethod(method = "submit")
    private void skyweave$boundedSubmit(Consumer<?> task, Operation<Void> original) {
        skyweave$admission().submit(task, RecordingAdmission.WAIT_NANOS);
    }
    @WrapMethod(method = "finish")
    private Path skyweave$closeAdmission(Operation<Path> original) {
        skyweave$admission().finish(() -> shouldStop.set(true), RecordingAdmission.FINISH_NANOS);
        return recordFolder;
    }
    @WrapMethod(method = "lambda$new$1")
    private void skyweave$workerLifetime(ReplayWriter writer, Operation<Void> original) {
        skyweave$admission().workerStarted();
        try { original.call(writer); }
        finally {
            try {
                if (error.get() != null || skyweave$retainedOutput().requested()) {
                    skyweave$retainedOutput().capture(((RecordingActionState)writer).skyweave$retainedWriterSource());
                }
            } catch (RuntimeException captureFailure) {
                skyweave$retainedOutput().captureFailure(captureFailure);
                com.mojang.logging.LogUtils.getLogger().error("Could not retain failed recording bytes", captureFailure);
            } finally { skyweave$admission().stopped(); }
        }
    }
    @WrapMethod(method = "lambda$writeReplayChunk$5")
    private void skyweave$retainChunkWrite(String name, String metadata, ReplayWriter writer, Operation<Void> original) {
        skyweave$taskChannel="native_chunk_or_metadata";skyweave$taskOutput=name;
        var retained = skyweave$retainedOutput();
        retained.beginChunk(name, metadata);
        original.call(name, metadata, writer);
        retained.committedChunk();
    }
    @WrapMethod(method = "writeChunkCacheFile")
    private void skyweave$observeCacheWrite(RegistryFriendlyByteBuf buffer,int index,Operation<Void> original) {
        var previousChannel=skyweave$taskChannel;var previousOutput=skyweave$taskOutput;
        skyweave$taskChannel="native_chunk_cache";skyweave$taskOutput="level_chunk_caches/"+index;
        original.call(buffer,index);
        skyweave$taskChannel=previousChannel;skyweave$taskOutput=previousOutput;
    }
    @WrapOperation(method = "lambda$writeReplayChunk$5", at = @At(value = "INVOKE",
            target = "Lcom/moulberry/flashback/io/ReplayWriter;popBytes()[B"), require = 1)
    private byte[] skyweave$retainPoppedBytes(ReplayWriter writer, Operation<byte[]> original) {
        int state = writer.state;
        var bytes = original.call(writer);
        skyweave$retainedOutput().popped(bytes, state);
        return bytes;
    }
    // Native code catches this particular encoder's Exception before opening an
    // action. Remember it on the saver worker so task completion cannot silently
    // accept the omitted payload. Raw-payload producer hooks keep their owner.
    @WrapOperation(method = "lambda$writeGamePackets$3", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/codec/StreamCodec;encode(Ljava/lang/Object;Ljava/lang/Object;)V", ordinal = 1), require = 1)
    private void skyweave$observePayloadEncoding(net.minecraft.network.codec.StreamCodec<Object,Object> codec,
                                                Object buffer,Object packet,Operation<Void> original) {
        try { original.call(codec,buffer,packet); }
        catch (RuntimeException failure) {
            if (skyweave$packetFailure == null) {
                skyweave$packetFailure=failure;
                skyweave$failedPayload="custom_payload";
                try {
                    if(packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket payload)
                        skyweave$failedPayload="custom_payload:"+payload.payload().type().id();
                } catch (RuntimeException observation) { if(observation!=failure)failure.addSuppressed(observation); }
            }
            throw failure;
        }
    }
    @WrapOperation(method = "lambda$new$1", at = @At(value = "INVOKE",
            target = "Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V"), require = 1)
    private void skyweave$settleAction(Consumer<?> task, Object writer, Operation<Void> original) throws Throwable {
        var state = (RecordingActionState)writer;
        state.skyweave$beginRecordingTask();skyweave$taskChannel=null;skyweave$taskOutput=null;
        skyweave$packetFailure=null;skyweave$failedPayload=null;
        skyweave$admission().taskTaken();
        try {
            original.call(task, writer);
            if (skyweave$packetFailure != null) throw skyweave$packetFailure;
            if (state.skyweave$hasIncompleteAction()) throw new IllegalStateException("Recording task ended with an incomplete action");
        }
        catch (Throwable failure) {
            if (skyweave$packetFailure != null) {
                skyweave$taskChannel="native_packet";skyweave$taskOutput=skyweave$failedPayload;
            }
            try {
                var point=state.skyweave$recordingProgress();
                skyweave$failedPoint=skyweave$taskChannel == null ? point : point.outputChannel(skyweave$taskChannel,skyweave$taskOutput);
            } catch (Throwable observation) { if (observation != failure) failure.addSuppressed(observation); }
            try { skyweave$admission().failed(failure); }
            catch (Throwable cleanup) { failure.addSuppressed(cleanup); }
            try { state.skyweave$abortRecordingAction(); }
            catch (Throwable cleanup) { failure.addSuppressed(cleanup); }
            throw failure;
        }
    }
}
