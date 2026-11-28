package design.inherent.skyweavecompat.mixin.dh;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.seibel.distanthorizons.core.file.fullDatafile.RemoteFullDataSourceProvider;
import com.seibel.distanthorizons.core.generation.queues.LodRequestModule;
import com.seibel.distanthorizons.core.level.ClientLevelModule;
import com.seibel.distanthorizons.core.level.DhClientLevel;
import com.seibel.distanthorizons.core.level.IDhLevel;
import com.seibel.distanthorizons.core.multiplayer.client.SyncOnLoadRequestQueue;
import com.seibel.distanthorizons.core.network.event.ScopedNetworkEventSource;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.IClientLevelWrapper;
import design.inherent.skyweavecompat.dh.InitializationRollback;
import design.inherent.skyweavecompat.dh.LevelBinding;
import java.io.Closeable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Preserve successful native construction and undo acquired ownership only if its caller fails. */
@Mixin(value = DhClientLevel.class, remap = false)
abstract class ClientLevelInitializationMixin {
    @Unique private static final String SKYWEAVE_CONSTRUCTOR = "<init>(Lcom/seibel/distanthorizons/core/file/structure/ISaveStructure;Lcom/seibel/distanthorizons/core/wrapperInterfaces/world/IClientLevelWrapper;Ljava/io/File;Lcom/seibel/distanthorizons/core/multiplayer/client/ClientNetworkState;)V";
    @WrapOperation(method = SKYWEAVE_CONSTRUCTOR, at = @At(value = "INVOKE", target =
            "Lcom/seibel/distanthorizons/core/wrapperInterfaces/world/IClientLevelWrapper;setDhLevel(Lcom/seibel/distanthorizons/core/level/IDhLevel;)V"), require = 1, allow = 1)
    private void skyweave$trackBinding(IClientLevelWrapper wrapper, IDhLevel owner, Operation<Void> original) {
        if (!(wrapper instanceof LevelBinding binding)) { original.call(wrapper, owner); return; }
        var previous = wrapper.getDhLevel();
        original.call(wrapper, owner);
        InitializationRollback.withdrawOnFailure(failure -> binding.skyweave$compareAndSetLevel(owner, previous));
    }

    @ModifyExpressionValue(method = SKYWEAVE_CONSTRUCTOR, at = @At(value = "NEW", target = "com/seibel/distanthorizons/core/network/event/ScopedNetworkEventSource"), require = 1, allow = 1)
    private ScopedNetworkEventSource skyweave$trackNetworkScope(ScopedNetworkEventSource source) {
        InitializationRollback.withdrawOnFailure(failure -> source.close()); return source;
    }

    @ModifyExpressionValue(method = SKYWEAVE_CONSTRUCTOR, at = @At(value = "NEW", target = "com/seibel/distanthorizons/core/multiplayer/client/SyncOnLoadRequestQueue"), require = 1, allow = 1)
    private SyncOnLoadRequestQueue skyweave$trackSyncQueue(SyncOnLoadRequestQueue queue) {
        InitializationRollback.releaseOnFailure(failure -> queue.startClosingAsync(true).whenComplete((ignored, cleanup) -> {
            if (cleanup != null && cleanup != failure) failure.addSuppressed(cleanup);
        })); return queue;
    }

    @ModifyExpressionValue(method = SKYWEAVE_CONSTRUCTOR, at = @At(value = "NEW", target = "com/seibel/distanthorizons/core/file/fullDatafile/RemoteFullDataSourceProvider"), require = 1, allow = 1)
    private RemoteFullDataSourceProvider skyweave$trackProvider(RemoteFullDataSourceProvider provider) {
        InitializationRollback.releaseOnFailure(failure -> provider.close()); return provider;
    }

    @ModifyExpressionValue(method = SKYWEAVE_CONSTRUCTOR, at = @At(value = "NEW", target = "com/seibel/distanthorizons/core/generation/queues/LodRequestModule"), require = 1, allow = 1)
    private LodRequestModule skyweave$trackRequests(LodRequestModule module) {
        InitializationRollback.withdrawOnFailure(failure -> module.close()); return module;
    }

    @ModifyExpressionValue(method = SKYWEAVE_CONSTRUCTOR, at = @At(value = "NEW", target = "com/seibel/distanthorizons/core/level/ClientLevelModule"), require = 1, allow = 1)
    private ClientLevelModule skyweave$trackClient(ClientLevelModule module) {
        InitializationRollback.releaseOnFailure(failure -> module.close()); return module;
    }

    @ModifyExpressionValue(method = SKYWEAVE_CONSTRUCTOR, at = @At(value = "INVOKE", target =
            "Lcom/seibel/distanthorizons/core/multiplayer/client/ClientNetworkState;addSessionConfigListener(Ljava/lang/Runnable;)Ljava/io/Closeable;"), require = 1, allow = 1)
    private Closeable skyweave$trackConfigSubscription(Closeable subscription) {
        InitializationRollback.withdrawOnFailure(failure -> subscription.close()); return subscription;
    }
}
