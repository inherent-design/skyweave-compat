package design.inherent.skyweavecompat.mixin.dh;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.seibel.distanthorizons.core.api.internal.chunkUpdating.ChunkPosQueue;
import com.seibel.distanthorizons.core.api.internal.chunkUpdating.ChunkUpdateData;
import com.seibel.distanthorizons.core.api.internal.chunkUpdating.ChunkUpdateQueueManager;
import design.inherent.skyweavecompat.dh.UpdateQueueWait;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Park only DH's own worker after a non-progressing native pass. */
@Mixin(value = ChunkUpdateQueueManager.class, remap = false)
abstract class UpdateQueueProgressMixin {
    @Shadow @Final public ChunkPosQueue updateQueue;
    @Shadow @Final public ChunkPosQueue preUpdateQueue;
    @Shadow @Final public static long UPDATE_DEBOUNCE_NANOS;
    @Unique private volatile UpdateQueueWait skyweave$retryWait;

    @Unique private UpdateQueueWait skyweave$wait() {
        // DH starts its worker inside the constructor, before Mixin field initializers may run.
        UpdateQueueWait value = skyweave$retryWait;
        if (value == null) synchronized (this) {
            value = skyweave$retryWait;
            if (value == null) skyweave$retryWait = value = new UpdateQueueWait();
        }
        return value;
    }

    @WrapOperation(method = "runQueueingLoop", at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/core/api/internal/chunkUpdating/ChunkUpdateQueueManager;processQueue()V"), require = 1)
    private void skyweave$progress(ChunkUpdateQueueManager manager, Operation<Void> original) {
        UpdateQueueWait wait = skyweave$wait();
        wait.beginPass();
        original.call(manager);
        if (preUpdateQueue.isEmpty() && !updateQueue.isEmpty()) wait.awaitRetry();
    }

    // 3.4 peeks before debounce/executor admission, so no requeue happens on those paths.
    @WrapOperation(method = "tryDispatchReadyChunkUpdate", at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/core/api/internal/chunkUpdating/ChunkPosQueue;peekClosest()Lcom/seibel/distanthorizons/core/api/internal/chunkUpdating/ChunkUpdateData;"), require = 1)
    private ChunkUpdateData skyweave$pending(ChunkPosQueue queue, Operation<ChunkUpdateData> original) {
        var data = original.call(queue);
        if (data != null) skyweave$wait().retried(System.nanoTime() - data.firstQueuedNanoTime, UPDATE_DEBOUNCE_NANOS);
        return data;
    }

    // Only successful submission counts as progress. DH 3.5 invokes the concrete
    // executor. Require one matching call in total, including on retained 3.4.
    @Inject(method = "tryDispatchReadyChunkUpdate", require = 1, allow = 1, at = {
            @At(value = "INVOKE", shift = At.Shift.AFTER,
                    target = "Ljava/util/concurrent/AbstractExecutorService;execute(Ljava/lang/Runnable;)V"),
            @At(value = "INVOKE", shift = At.Shift.AFTER,
                    target = "Lcom/seibel/distanthorizons/core/util/threading/PriorityTaskPicker$Executor;execute(Ljava/lang/Runnable;)V")
    })
    private void skyweave$dispatch(CallbackInfo ci) {
        skyweave$wait().dispatched();
    }

    @Inject(method = {"addItemToQueue", "setCenter", "clear"}, at = @At("RETURN"))
    private void skyweave$wake(CallbackInfo ci) { skyweave$wait().signal(); }

    @Inject(method = "close", at = @At("HEAD"))
    private void skyweave$close(CallbackInfo ci) { skyweave$wait().close(); }
}
