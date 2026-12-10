package design.inherent.skyweavecompat.mixin.construction;

import dev.tazer.offgrid.world.Connections;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Resolve logged connectors only inside Offgrid's existing thread-local viewer scope. */
@Mixin(targets = "net.caffeinemc.mods.sodium.client.world.LevelSlice", remap = false)
public abstract class OffgridSodiumConnectionViewMixin {
    @Inject(method = "getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void skyweave$nativeConnectorView(BlockPos pos, CallbackInfoReturnable<BlockState> callback) {
        BlockState viewed = Connections.viewedAt((BlockGetter) this, pos);
        if (viewed != null) callback.setReturnValue(viewed);
    }
}
