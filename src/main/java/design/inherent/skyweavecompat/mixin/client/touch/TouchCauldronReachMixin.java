package design.inherent.skyweavecompat.mixin.client.touch;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import design.inherent.skyweavecompat.client.touch.EnhancedCauldronContacts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import strm.touchnmotion.blockuse.BlockTarget;
import strm.touchnmotion.interaction.InteractionContext;

/** Request native bounded body assistance, preserving the native motion and option owners. */
@Mixin(targets = "strm.touchnmotion.blockuse.BlockUse", priority = 1500, remap = false)
abstract class TouchCauldronReachMixin {
    @WrapOperation(method = "collect(Lstrm/touchnmotion/interaction/InteractionContext;Ljava/util/List;)V", at = @At(value = "INVOKE",
            target = "Lstrm/touchnmotion/blockuse/BlockTarget;reachPose()Z"), require = 2, allow = 2)
    private boolean skyweave$reach(BlockTarget target, Operation<Boolean> original,
            @Local(argsOnly = true) InteractionContext context) {
        return EnhancedCauldronContacts.reachPolicy(context, target, original.call(target));
    }

    @WrapOperation(method = "collect(Lstrm/touchnmotion/interaction/InteractionContext;Ljava/util/List;)V", at = @At(value = "INVOKE",
            target = "Lstrm/touchnmotion/blockuse/BlockTarget;balancesReach()Z"), require = 1, allow = 1)
    private boolean skyweave$balance(BlockTarget target, Operation<Boolean> original,
            @Local(argsOnly = true) InteractionContext context) {
        return EnhancedCauldronContacts.reachPolicy(context, target, original.call(target));
    }
}
