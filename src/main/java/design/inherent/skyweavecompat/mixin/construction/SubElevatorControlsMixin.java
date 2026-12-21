/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.construction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Reject unloaded packet targets before native lookup, retaining projected reach and floor rules. */
@Mixin(targets = "com.charliewk.subelevators.network.SelectFloorPacket", remap = false)
abstract class SubElevatorControlsMixin {
    @WrapOperation(method = "handle", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"), require = 1, allow = 1)
    private static BlockState skyweave$loadedControls(ServerLevel level, BlockPos pos, Operation<BlockState> original) {
        return level.hasChunkAt(pos) ? original.call(level, pos) : Blocks.AIR.defaultBlockState();
    }
}
