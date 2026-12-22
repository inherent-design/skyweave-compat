package design.inherent.skyweavecompat.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import design.inherent.skyweavecompat.terrain.GeologicalGenerator;
import net.minecraft.world.level.levelgen.placement.CountPlacement;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.RepeatingPlacement;
import org.sathrek.sky_archipelago.worldgen.generator.core.SkyIslandChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Change the original repeat bound before individual square and height draws. */
@Mixin(RepeatingPlacement.class)
public abstract class OreCountMixin {
    @ModifyExpressionValue(method = "getPositions", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/placement/RepeatingPlacement;count(Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;)I"))
    private int skyweave$oreAttempts(int count, PlacementContext context) {
        if (!((Object)this instanceof CountPlacement)
                || !(context.generator() instanceof SkyIslandChunkGenerator generator)
                || !((GeologicalGenerator)(Object)generator).skyweave$isEnabled()) return count;
        var root = context.topFeature().orElse(null);
        if (root == null || root.placement().isEmpty() || root.placement().getFirst() != (Object)this) return count;
        var entry = ((GeologicalGenerator)(Object)generator).skyweave$ores().lookup(root);
        return entry == null || entry.attempts() == 0 ? count : entry.attempts();
    }
}
