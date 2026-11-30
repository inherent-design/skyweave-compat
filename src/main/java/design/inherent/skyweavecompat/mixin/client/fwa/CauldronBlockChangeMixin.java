package design.inherent.skyweavecompat.mixin.client.fwa;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.client.fwa.CauldronTransitions;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = Level.class, remap = false)
abstract class CauldronBlockChangeMixin {
    @WrapMethod(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z")
    private boolean skyweave$oldContents(BlockPos pos, BlockState state, int flags, int depth, Operation<Boolean> original) {
        if (!((Object) this instanceof ClientLevel level)) return original.call(pos, state, flags, depth);
        return CauldronTransitions.blockChange(level, pos, state, () -> original.call(pos, state, flags, depth));
    }
}
