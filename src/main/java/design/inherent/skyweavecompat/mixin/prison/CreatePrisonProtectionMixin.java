package design.inherent.skyweavecompat.mixin.prison;

import design.inherent.skyweaveprison.PrisonContent;
import com.simibubi.create.api.contraption.BlockMovementChecks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=BlockMovementChecks.class,remap=false)
abstract class CreatePrisonProtectionMixin {
    @Inject(method="isMovementAllowed(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z",at=@At("HEAD"),cancellable=true,require=1)
    private static void skyweave$fixedPrison(BlockState state,Level level,BlockPos pos,CallbackInfoReturnable<Boolean> result) {
        if(level.dimension().equals(PrisonContent.DIMENSION))result.setReturnValue(false);
    }
}
