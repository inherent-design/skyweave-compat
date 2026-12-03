/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.inventory;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.harvest.ExpandedHarvests;
import design.inherent.skyweavecompat.harvest.HarvestFootprints;
import io.github.jamalam360.rightclickharvest.RightClickHarvest;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "io.github.jamalam360.rightclickharvest.RightClickHarvest", remap = false)
abstract class RchHoeFootprintsMixin {
    @ModifyExpressionValue(method = "onBlockUse", at = @At(value = "FIELD",
            target = "Lio/github/jamalam360/rightclickharvest/Config;harvestInRadius:Z"), require = 1, allow = 1)
    private static boolean skyweave$replaceNativeLoop(boolean original) { return false; }

    @WrapMethod(method = "onBlockUse")
    private static InteractionResult skyweave$footprint(Player player, Level level, InteractionHand hand,
            BlockHitResult hit, boolean initial, Operation<InteractionResult> original) {
        if (player.isSpectator() || player.isCrouching() || hand != InteractionHand.MAIN_HAND)
            return original.call(player, level, hand, hit, initial);
        if (!level.hasChunkAt(hit.getBlockPos())) return InteractionResult.PASS;
        boolean root = ExpandedHarvests.enter();
        var state = level.getBlockState(hit.getBlockPos());
        var block = state.getBlock();
        var facing = player.getDirection();
        var tool = player.getItemInHand(hand);
        try {
            var result = original.call(player, level, hand, hit, initial);
            boolean nativeCrop = block instanceof CropBlock || block instanceof CocoaBlock || block instanceof NetherWartBlock;
            if (initial && nativeCrop && result == InteractionResult.SUCCESS && RightClickHarvest.CONFIG.get().harvestInRadius
                    && !(design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.RCH_EXPANDED_CROPS)
                        && ExpandedHarvests.handles(state))
                    && !state.is(RightClickHarvest.RADIUS_HARVEST_BLACKLIST)
                    && player.getItemInHand(hand) == tool && !tool.isEmpty())
                HarvestFootprints.neighbors(player, level, hand, hit, facing, true);
            return result;
        } finally { ExpandedHarvests.exit(root); }
    }
}
