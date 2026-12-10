/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.amendments;

import net.mehvahdjukaar.amendments.common.block.CommonCauldronCode;
import net.mehvahdjukaar.amendments.common.block.DyeCauldronBlock;
import net.mehvahdjukaar.amendments.common.block.ModCauldronBlock;
import net.mehvahdjukaar.amendments.common.tile.LiquidCauldronBlockTile;
import net.mehvahdjukaar.amendments.reg.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Refresh native heat after the original successful conversion has initialized its dye fluid. */
@Mixin(targets = "net.mehvahdjukaar.amendments.events.behaviors.CauldronDyeWater", remap = false)
abstract class DyeCauldronHeatMixin {
    @Inject(method = "tryPerformingAction(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;",
            at = @At(value = "INVOKE", target = "Lnet/mehvahdjukaar/amendments/common/block/DyeCauldronBlock;playDyeSoundAndConsume(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;)V", shift = At.Shift.AFTER),
            require = 1, allow = 1)
    private void skyweave$refreshNativeHeat(BlockState previous, BlockPos pos, Level level,
            Player player, InteractionHand hand, ItemStack item, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        if (level.isClientSide) return;
        var current = level.getBlockState(pos);
        if (current.getBlock().getClass() != DyeCauldronBlock.class
                || !(level.getBlockEntity(pos) instanceof LiquidCauldronBlockTile tile)
                || tile.getClass() != LiquidCauldronBlockTile.class) return;
        // The original handler has already set this tank. Preserve that same
        // stack, its color/components/count, and every original action effect.
        var fluid = tile.getSoftFluidTank().getFluid();
        if (!fluid.is(ModRegistry.DYE_SOFT_FLUID) || fluid.getCount() != current.getValue(DyeCauldronBlock.LEVEL)) return;
        boolean boiling = CommonCauldronCode.shouldBoil(level.getBlockState(pos.below()), fluid, level, pos.below());
        if (current.getValue(ModCauldronBlock.BOILING) != boiling)
            level.setBlockAndUpdate(pos, current.setValue(ModCauldronBlock.BOILING, boiling));
    }
}
