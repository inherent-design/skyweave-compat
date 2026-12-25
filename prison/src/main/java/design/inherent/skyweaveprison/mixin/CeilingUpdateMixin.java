/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.mixin;

import design.inherent.skyweaveprison.PrisonContent;
import design.inherent.skyweaveprison.client.NightCeiling;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
abstract class CeilingUpdateMixin {
    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void prison$updateCeiling(BlockPos pos, BlockState state, boolean moving,
                                       CallbackInfoReturnable<BlockState> result) {
        var previous = result.getReturnValue();
        if (previous == null || !PrisonContent.active()) return;
        var chunk = (LevelChunk)(Object)this;
        if (chunk.getLevel() instanceof ClientLevel level &&
                (previous.is(PrisonContent.SKY.get()) != state.is(PrisonContent.SKY.get())
                        || previous.is(PrisonContent.MIRROR.get()) || state.is(PrisonContent.MIRROR.get()))) {
            if (previous.is(PrisonContent.MIRROR.get()) && previous != state
                    && level.dimension().equals(PrisonContent.DIMENSION))
                design.inherent.reflection.client.MirrorPass.forget(chunk.getPos().toLong(), pos);
            NightCeiling.invalidate(level, chunk.getPos().toLong());
        }
    }
}
