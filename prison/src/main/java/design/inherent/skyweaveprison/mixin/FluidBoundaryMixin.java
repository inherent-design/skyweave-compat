package design.inherent.skyweaveprison.mixin;

import design.inherent.skyweaveprison.PrisonContent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FlowingFluid.class)
abstract class FluidBoundaryMixin {
    @Inject(method="tick",at=@At("HEAD"),cancellable=true,require=1)
    private void prison$noGeographyMutation(Level level,BlockPos pos,FluidState state,CallbackInfo result) {
        if(level.dimension().equals(PrisonContent.DIMENSION))result.cancel();
    }
}
