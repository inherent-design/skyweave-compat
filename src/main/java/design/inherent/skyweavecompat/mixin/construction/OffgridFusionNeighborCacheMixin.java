package design.inherent.skyweavecompat.mixin.construction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.tazer.offgrid.world.Connections;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Fusion fills this cache lazily, after the compiler's model-data scope has ended. */
@Mixin(targets = "com.supermartijn642.fusion.texture.types.connecting.SurroundingBlockCache", remap = false)
public abstract class OffgridFusionNeighborCacheMixin {
    @Shadow @Final private BlockPos pos;
    @Shadow public abstract BlockState getCenter();

    @WrapOperation(method = "getState(III)Lnet/minecraft/world/level/block/state/BlockState;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/BlockAndTintGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"),
            require = 1, allow = 1)
    private BlockState skyweave$nativeConnectorLookup(BlockAndTintGetter view, BlockPos lookup,
            Operation<BlockState> original) {
        // The center is already cached by the native constructor. Offgrid copies the
        // origin into its scope and restores the previous scope even on failure.
        return Connections.viewing(getCenter(), pos, () -> original.call(view, lookup));
    }
}
