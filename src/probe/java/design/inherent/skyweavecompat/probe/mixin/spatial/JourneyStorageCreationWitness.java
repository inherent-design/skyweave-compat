/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.spatial;

import design.inherent.skyweavecompat.probe.PrisonStorageCreation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
abstract class JourneyStorageCreationWitness {
    @Inject(method="getBlockEntity(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/chunk/LevelChunk$EntityCreationType;)Lnet/minecraft/world/level/block/entity/BlockEntity;",at=@At("HEAD"),require=1,allow=1)
    private void prison$lookup(BlockPos position,LevelChunk.EntityCreationType creation,CallbackInfoReturnable<BlockEntity> ci) {
        PrisonStorageCreation.record(position,"lookup",creation.toString());
    }
    @Inject(method="setBlockEntity",at=@At("HEAD"),require=1,allow=1)
    private void prison$created(BlockEntity entity,CallbackInfo ci) {
        PrisonStorageCreation.record(entity.getBlockPos(),"set",entity.getClass().getName());
    }
}
