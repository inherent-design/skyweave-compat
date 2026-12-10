package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ConstructionCollisionWitness;
import dev.ryanhcode.sable.api.physics.callback.BlockSubLevelCollisionCallback;
import net.minecraft.core.BlockPos;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Original arguments/result untouched; exact optional-provider gate lives in the probe plugin. */
@Mixin(targets = "dev.ryanhcode.sable.physics.callback.FragileBlockCallback", remap = false)
abstract class ConstructionSableCollisionWitnessMixin {
    @Inject(method = "sable$onCollision", at = @At("HEAD"))
    private void skyweave$observedCollision(BlockPos own, BlockPos other, Vector3d point, double velocity,
            CallbackInfoReturnable<BlockSubLevelCollisionCallback.CollisionResult> ci) {
        ConstructionCollisionWitness.observed(this, own, other, point, velocity);
    }
}
