package design.inherent.skyweavecompat.mixin.client.fwa;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import design.inherent.skyweavecompat.client.fwa.CauldronAnimation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Change only the original scheduled use-particle height; native effects and gameplay remain owners. */
@Mixin(value = AbstractCauldronBlock.class, priority = 1500, remap = false)
abstract class SubtleCauldronParticleMixin {
    @ModifyExpressionValue(method = "@skyweave:subtlecauldron(particles)", at = @At(value = "INVOKE",
            target = "Leinstein/subtle_effects/util/Util;getCauldronFillHeight(Lnet/minecraft/world/level/block/state/BlockState;)D"),
            require = 1, allow = 1)
    private static double skyweave$visibleSurface(double nativeHeight, @Local(argsOnly = true) Level level,
            @Local(argsOnly = true) BlockPos pos) {
        return CauldronAnimation.particleHeight(level, pos, nativeHeight);
    }
}
