package design.inherent.skyweavecompat.mixin.construction;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.tazer.offgrid.world.Connections;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;

/** Native pane end-cap culling needs the same connector view as model preparation. */
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockOcclusionCache", remap = false)
public abstract class OffgridSodiumFaceViewMixin {
    @WrapMethod(method = "shouldDrawSide(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z")
    private boolean skyweave$nativeConnectorFace(BlockState state, BlockGetter view, BlockPos pos, Direction side,
            Operation<Boolean> original) {
        return Connections.viewing(state, pos, () -> original.call(state, view, pos, side));
    }
}
