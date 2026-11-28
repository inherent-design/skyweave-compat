package design.inherent.skyweavecompat.mixin.dh;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.seibel.distanthorizons.core.file.structure.ISaveStructure;
import com.seibel.distanthorizons.core.level.DhClientLevel;
import com.seibel.distanthorizons.core.multiplayer.client.ClientNetworkState;
import com.seibel.distanthorizons.core.world.DhClientWorld;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.IClientLevelWrapper;
import design.inherent.skyweavecompat.dh.InitializationRollback;
import design.inherent.skyweavecompat.dh.LevelBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = DhClientWorld.class, remap = false)
abstract class ClientLevelFactoryMixin {
    @WrapMethod(method = "createClientLevel")
    private DhClientLevel skyweave$retryFailedInitialization(IClientLevelWrapper wrapper, Operation<DhClientLevel> original) {
        if (!(wrapper instanceof LevelBinding binding)) return original.call(wrapper);
        var admission = binding.skyweave$initializationAdmission();
        if (!admission.begin(System.nanoTime())) return null;
        try { return original.call(wrapper); }
        finally { admission.finish(); }
    }
    @WrapOperation(method = "createClientLevel", at = @At(value = "NEW", target =
            "(Lcom/seibel/distanthorizons/core/file/structure/ISaveStructure;Lcom/seibel/distanthorizons/core/wrapperInterfaces/world/IClientLevelWrapper;Lcom/seibel/distanthorizons/core/multiplayer/client/ClientNetworkState;)Lcom/seibel/distanthorizons/core/level/DhClientLevel;"), require = 1, allow = 1)
    private DhClientLevel skyweave$exceptionSafeInitialization(ISaveStructure save, IClientLevelWrapper wrapper,
            ClientNetworkState network, Operation<DhClientLevel> original) throws Throwable {
        // Level cleanup requires an atomic withdrawal of the partial binding. Unknown wrappers
        // retain their native level lifecycle; repository failure cleanup remains independent.
        if (!(wrapper instanceof LevelBinding)) return original.call(save, wrapper, network);
        try { return InitializationRollback.initialize(() -> original.call(save, wrapper, network)); }
        catch (Throwable failure) {
            try {
                if (wrapper instanceof LevelBinding binding) binding.skyweave$initializationAdmission().failed(System.nanoTime());
            } catch (Throwable bookkeeping) {
                if (bookkeeping != failure) failure.addSuppressed(bookkeeping);
            }
            throw failure;
        }
    }
}
