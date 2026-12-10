package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ConstructionRenderWitness;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Read-only, bounded observation of real Fusion processor cache reads. */
@Mixin(targets = "com.supermartijn642.fusion.texture.types.connecting.SurroundingBlockCache", remap = false)
public abstract class ConstructionFusionCacheWitnessMixin {
    @Shadow @Final private BlockPos pos;

    @Inject(method = "getState(III)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("RETURN"), require = 1, allow = 1)
    private void skyweave$observe(int x, int y, int z, CallbackInfoReturnable<BlockState> callback) {
        ConstructionRenderWitness.fusion(pos, x, y, z, callback.getReturnValue());
    }
}
