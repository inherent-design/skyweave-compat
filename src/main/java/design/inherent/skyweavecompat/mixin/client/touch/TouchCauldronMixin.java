package design.inherent.skyweavecompat.mixin.client.touch;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import design.inherent.skyweavecompat.client.touch.EnhancedCauldronContacts;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Preserve the original snapshot, motion, washing and dispatch owners. */
@Mixin(targets = "strm.touchnmotion.blockuse.vanilla.Cauldron", priority = 1500, remap = false)
abstract class TouchCauldronMixin {
    @WrapOperation(method = "changed(Lnet/minecraft/core/BlockPos;Ljava/lang/Object;Ljava/lang/Object;)Lstrm/touchnmotion/blockuse/BlockTarget$Gesture;",
            at = @At(value = "INVOKE", target = "Lstrm/touchnmotion/blockuse/vanilla/Cauldron;fill(Lnet/minecraft/world/level/block/state/BlockState;)I"),
            require = 2, allow = 2)
    private int skyweave$nativeChangedLevel(BlockState state, Operation<Integer> original) {
        return EnhancedCauldronContacts.changedLevel(state, original.call(state));
    }

    @ModifyExpressionValue(method = "surface(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lstrm/touchnmotion/blockuse/BlockTarget$Spot;",
            at = @At(value = "CONSTANT", args = "doubleValue=15.0"), require = 1, allow = 1)
    private static double skyweave$nativeSurface(double original, @Local(argsOnly = true) BlockState state) {
        return EnhancedCauldronContacts.surfaceUnits(state, original);
    }
}
