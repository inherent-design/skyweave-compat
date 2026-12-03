/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.harvest;

import design.inherent.skyweavecompat.mixin.inventory.RchHarvestAccess;
import io.github.jamalam360.rightclickharvest.RightClickHarvest;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/** One bounded offset policy for native RCH crops and the optional attached-fruit adapter. */
public final class HarvestFootprints {
    public enum Shape { SINGLE, FORWARD, CROSS, SQUARE, DIAMOND_5, DIAMOND_7 }
    private HarvestFootprints() {}
    public static Shape shape(ItemStack tool, boolean redesigned) {
        if (redesigned) {
            if (tool.is(Items.WOODEN_HOE)) return Shape.FORWARD;
            if (tool.is(Items.STONE_HOE)) return Shape.CROSS;
            if (tool.is(Items.IRON_HOE)) return Shape.SQUARE;
            if (tool.is(Items.GOLDEN_HOE) || tool.is(Items.DIAMOND_HOE)) return Shape.DIAMOND_5;
            if (tool.is(Items.NETHERITE_HOE)) return Shape.DIAMOND_7;
        }
        // Unassigned modded hoes preserve RCH's existing tag priorities and geometry.
        if (tool.is(RightClickHarvest.HIGH_TIER_HOES)) return Shape.DIAMOND_5;
        if (tool.is(RightClickHarvest.MID_TIER_HOES)) return Shape.SQUARE;
        if (tool.is(RightClickHarvest.LOW_TIER_HOES)) return Shape.CROSS;
        return Shape.SINGLE;
    }
    public static List<BlockPos> offsets(Shape shape, Direction facing) {
        if (shape == Shape.SINGLE) return List.of(BlockPos.ZERO);
        if (shape == Shape.FORWARD) return List.of(BlockPos.ZERO, BlockPos.ZERO.relative(facing));
        int radius = shape == Shape.DIAMOND_7 ? 3 : shape == Shape.DIAMOND_5 ? 2 : 1;
        var result = new ArrayList<BlockPos>(); result.add(BlockPos.ZERO);
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
            if (x == 0 && z == 0 || shape != Shape.SQUARE && Math.abs(x) + Math.abs(z) > radius) continue;
            result.add(new BlockPos(x, 0, z));
        }
        return List.copyOf(result);
    }
    public static void neighbors(Player player, Level level, InteractionHand hand, BlockHitResult hit,
            Direction facing, boolean redesigned) {
        ItemStack tool = player.getItemInHand(hand);
        if (tool.isEmpty() || !RchHarvestAccess.skyweave$isHoe(tool)) return;
        var offsets = offsets(shape(tool, redesigned), facing);
        for (var offset : offsets) {
            if (offset.equals(BlockPos.ZERO)) continue;
            // Native wear can break the held hoe during any successful target. Never continue bare-handed.
            if (tool.isEmpty() || player.getItemInHand(hand) != tool) break;
            var pos = hit.getBlockPos().offset(offset);
            if (level.hasChunkAt(pos)) RightClickHarvest.onBlockUse(player, level, hand, hit.withPosition(pos), false);
        }
    }
}
