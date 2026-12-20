package design.inherent.skyweavecompat.mixin.construction;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import dev.propulsionteam.propulsionsimulated.PropulsionConfig;
import dev.propulsionteam.propulsionsimulated.content.heat.burners.AbstractBurnerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Honor the native mixer switch at its consumer, leaving real heat and boiler callbacks untouched. */
@Mixin(targets = "com.simibubi.create.content.processing.basin.BasinBlockEntity", remap = false)
abstract class PropulsionMixerHeatMixin {
    @ModifyReturnValue(method = "getHeatLevelOf", at = @At("RETURN"), require = 1)
    private static HeatLevel skyweave$mixerHeat(HeatLevel original, BlockState source) {
        return source.getBlock() instanceof AbstractBurnerBlock && !PropulsionConfig.BURNERS_POWER_HEATED_MIXERS.get()
                ? HeatLevel.NONE : original;
    }
}
