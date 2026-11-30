package design.inherent.skyweavecompat.mixin.client.fwa;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.client.fwa.CauldronAnimation;
import design.inherent.skyweavecompat.client.fwa.CauldronTransitions;
import fr.madu59.fwa.FancyWorldAnimationsClient;
import fr.madu59.fwa.anims.LayeredCauldronAnimation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = FancyWorldAnimationsClient.class, remap = false)
abstract class CauldronUpdateMixin {
    @WrapMethod(method = "onBlockUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;Z)V")
    private static void skyweave$transition(BlockPos pos, BlockState before, BlockState after, boolean force, Operation<Void> original) {
        CauldronTransitions.update(pos, before, after, force, (p, a, b, f) -> original.call(p, a, b, f));
    }

    @WrapMethod(method = "shouldStartAnimation(ZZLfr/madu59/fwa/FancyWorldAnimationsClient$Type;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)Z")
    private static boolean skyweave$enhancedLevels(boolean wasOpen, boolean isOpen, FancyWorldAnimationsClient.Type type,
            BlockState before, BlockState after, BlockPos pos, Operation<Boolean> original) {
        boolean nativeResult = original.call(wasOpen, isOpen, type, before, after, pos);
        return nativeResult || type == FancyWorldAnimationsClient.Type.LAYERED_CAULDRON && CauldronTransitions.changesHeight(pos);
    }

    @WrapOperation(method = "createAnimation", at = @At(value = "NEW", target = "fr/madu59/fwa/anims/LayeredCauldronAnimation"), require = 1, allow = 1)
    private static LayeredCauldronAnimation skyweave$resolvedAnimation(BlockPos pos, double start, boolean wasOpen, boolean isOpen,
            BlockState before, BlockState after, Operation<LayeredCauldronAnimation> original) {
        var ready = CauldronTransitions.current(pos);
        return ready == null ? original.call(pos, start, wasOpen, isOpen, before, after)
                : new CauldronAnimation(pos, start, wasOpen, isOpen, before, after, ready.change(), ready.afterFrame());
    }
}
