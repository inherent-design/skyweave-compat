package design.inherent.skyweavecompat.mixin.dh;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.seibel.distanthorizons.core.sql.repo.AbstractDhRepo;
import design.inherent.skyweavecompat.dh.InitializationRollback;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A failed schema/open must not leave the failed repository in DH's process-wide registry. */
@Mixin(value = AbstractDhRepo.class, remap = false)
abstract class RepoInitializationMixin {
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE", target =
            "Lcom/seibel/distanthorizons/core/sql/DatabaseUpdater;runAutoUpdateScripts(Lcom/seibel/distanthorizons/core/sql/repo/AbstractDhRepo;)V"), require = 1, allow = 1)
    private void skyweave$closeFailedRepository(AbstractDhRepo<?, ?> repo, Operation<Void> original) throws Throwable {
        InitializationRollback.initialize(() -> {
            InitializationRollback.releaseOnFailure(failure -> repo.close());
            original.call(repo); return null;
        });
        // If the surrounding provider/level fails later, this successful repository is still owned
        // by that initialization. Native close is idempotent if its provider already closed it.
        InitializationRollback.releaseLastOnFailure(failure -> repo.close());
    }
}
