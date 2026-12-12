/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.sable;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.sable.TransferRetirement;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = SubLevelAssemblyHelper.class, remap = false)
abstract class SableBlockTransferScopeMixin {
    @WrapMethod(method = "moveBlocks(Lnet/minecraft/server/level/ServerLevel;Ldev/ryanhcode/sable/api/SubLevelAssemblyHelper$AssemblyTransform;Ljava/lang/Iterable;)V")
    private static void skyweave$wholeTransfer(ServerLevel level, SubLevelAssemblyHelper.AssemblyTransform transform,
            Iterable<BlockPos> positions, Operation<Void> original) {
        TransferRetirement.transfer(() -> original.call(level, transform, positions));
    }
}
