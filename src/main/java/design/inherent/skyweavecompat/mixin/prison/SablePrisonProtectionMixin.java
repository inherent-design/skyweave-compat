package design.inherent.skyweavecompat.mixin.prison;

import design.inherent.skyweaveprison.PrisonContent;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=SubLevelAssemblyHelper.class,remap=false)
abstract class SablePrisonProtectionMixin {
    @Inject(method="gatherConnectedBlocks(Lnet/minecraft/core/BlockPos;Lnet/minecraft/server/level/ServerLevel;ILdev/ryanhcode/sable/api/SubLevelAssemblyHelper$FrontierPredicate;)Ldev/ryanhcode/sable/api/SubLevelAssemblyHelper$GatherResult;",at=@At("HEAD"),cancellable=true,require=1)
    private static void skyweave$noAssembly(BlockPos pos,ServerLevel level,int limit,SubLevelAssemblyHelper.FrontierPredicate predicate,
                                           CallbackInfoReturnable<SubLevelAssemblyHelper.GatherResult> result) {
        if(level.dimension().equals(PrisonContent.DIMENSION))result.setReturnValue(new SubLevelAssemblyHelper.GatherResult(
                java.util.Set.of(),0,new dev.ryanhcode.sable.companion.math.BoundingBox3i(pos,pos),SubLevelAssemblyHelper.GatherResult.State.NO_BLOCKS));
    }
}
