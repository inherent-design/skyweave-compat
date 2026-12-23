package design.inherent.skyweaveprison.mixin;

import design.inherent.skyweaveprison.world.GeneratedActions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
abstract class GeneratedActionMixin {
    @Inject(method="setBlockState",at=@At("RETURN"),require=1)
    private void prison$invalidate(BlockPos pos,BlockState state,boolean moving,CallbackInfoReturnable<BlockState> result) {
        GeneratedActions.replaced((LevelChunk)(Object)this,pos,result.getReturnValue(),state);
    }
}
