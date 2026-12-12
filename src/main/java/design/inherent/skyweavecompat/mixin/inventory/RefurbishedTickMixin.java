/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.inventory;

import design.inherent.skyweavecompat.inventory.RefurbishedContentPolicy;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Stop the actual ticker dispatch, including foreign HEAD callbacks, without shrinking storage. */
@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$BoundTickingBlockEntity")
abstract class RefurbishedTickMixin {
    @Shadow @Final private BlockEntity blockEntity;
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void skyweave$stopProcessing(CallbackInfo callback) {
        if (RefurbishedContentPolicy.disabled(blockEntity.getBlockState())) {
            RefurbishedContentPolicy.retirePower(blockEntity);
            callback.cancel();
        }
    }
}
