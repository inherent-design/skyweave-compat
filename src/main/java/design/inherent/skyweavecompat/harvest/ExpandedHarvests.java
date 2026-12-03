/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.harvest;

import design.inherent.skyweavecompat.mixin.inventory.RchHarvestAccess;
import io.github.jamalam360.rightclickharvest.RightClickHarvest;
import io.github.jamalam360.rightclickharvest.RightClickHarvestPlatform;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Optional exact-version RCH extension. World changes and loot remain on the native owner thread. */
public final class ExpandedHarvests {
    private static final int MAX_COLUMN = 256;
    private static final ThreadLocal<Batch> BATCH = new ThreadLocal<>();
    private static final class Batch {
        final Set<BlockPos> visited = new HashSet<>();
        Pending pending;
    }
    private record Plan(BlockPos primary, List<BlockPos> cuts, Map<BlockPos, BlockState> states, boolean fruit) {}
    private record Pending(Level level, Player player, Plan plan) {}
    private ExpandedHarvests() {}
    public static boolean enter() {
        if (BATCH.get() != null) return false;
        BATCH.set(new Batch()); return true;
    }
    public static void exit(boolean root) { if (root) BATCH.remove(); }

    /** Null means this is not one of our exact block families; native RCH continues unchanged. */
    public static InteractionResult use(Player player, Level level, InteractionHand hand, BlockHitResult hit, boolean initial) {
        BlockPos clicked = hit.getBlockPos();
        BlockState state = level.getBlockState(clicked);
        boolean bamboo = state.is(Blocks.BAMBOO);
        boolean kelp = kelp(state);
        boolean fruit = fruit(state) || stem(state);
        if (!bamboo && !kelp && !fruit) return null;
        if (!fruit && hit.getDirection() == Direction.UP
                && player.getItemInHand(hand).is(bamboo ? Items.BAMBOO : Items.KELP)) return InteractionResult.PASS;
        Plan plan = fruit ? fruit(level, clicked, state) : column(level, clicked, bamboo);
        if (plan == null || !initial && !fruit) return InteractionResult.PASS;
        if (plan.cuts.stream().anyMatch(pos -> plan.states.get(pos).is(RightClickHarvest.BLACKLIST))) return InteractionResult.PASS;
        // A stem is only an alternate click target; fruit exclusions and radius policy still apply.
        var primaryState = plan.states.get(plan.primary);
        if (primaryState.is(RightClickHarvest.BLACKLIST)
                || !initial && primaryState.is(RightClickHarvest.RADIUS_HARVEST_BLACKLIST)) return InteractionResult.PASS;
        if (!level.mayInteract(player, plan.primary)) return InteractionResult.PASS;
        Batch batch = BATCH.get();
        if (batch == null) throw new IllegalStateException("Missing RCH batch owner");
        if (!batch.visited.add(plan.primary)) return InteractionResult.PASS;
        Pending previous = batch.pending;
        batch.pending = new Pending(level, player, plan);
        InteractionResult result;
        try {
            result = RchHarvestAccess.skyweave$complete(level, primaryState, plan.primary, player, hand,
                    player.getItemInHand(hand), RchHarvestAccess.skyweave$isHoe(player.getItemInHand(hand)), false,
                    () -> cut((ServerLevel) level, player, hand, plan));
        } finally { batch.pending = previous; }
        if (result == InteractionResult.SUCCESS && initial && plan.fruit
                && RightClickHarvest.CONFIG.get().harvestInRadius
                && !state.is(RightClickHarvest.RADIUS_HARVEST_BLACKLIST)
                && !primaryState.is(RightClickHarvest.RADIUS_HARVEST_BLACKLIST)
                && RchHarvestAccess.skyweave$isHoe(player.getItemInHand(hand))) radius(player, level, hand, hit);
        return result;
    }

    public static boolean refuseRemainder(Level level, BlockPos primary, Player player) {
        Batch batch = BATCH.get();
        Pending pending = batch == null ? null : batch.pending;
        if (pending == null || pending.level != level || pending.player != player || !pending.plan.primary.equals(primary)) return false;
        Plan plan = pending.plan;
        for (var entry : plan.states.entrySet()) {
            BlockPos pos = entry.getKey();
            if (!level.hasChunkAt(pos) || !level.mayInteract(player, pos)) return true;
            if (!pos.equals(primary)) {
                if (plan.cuts.contains(pos) && RightClickHarvestPlatform.postBreakEvent(level, pos, entry.getValue(), player)) return true;
                if (RightClickHarvestPlatform.postPlaceEvent(level, pos, player)) return true;
            }
        }
        // Event subscribers may have changed a target; refuse rather than acting on an old snapshot.
        return plan.states.entrySet().stream().anyMatch(entry -> !level.getBlockState(entry.getKey()).equals(entry.getValue()));
    }

    private static void cut(ServerLevel level, Player player, InteractionHand hand, Plan plan) {
        // The native helper already emitted the primary loot. Emit each other cut exactly once.
        for (var pos : plan.cuts) if (!pos.equals(plan.primary))
            RchHarvestAccess.skyweave$drops(plan.states.get(pos), level, pos, player, player.getItemInHand(hand), false);
        for (var pos : plan.cuts) level.removeBlock(pos, false);
        // Normal neighbor updates restore the mature stem or the remaining kelp head; no seed is consumed.
    }

    private static Plan column(Level level, BlockPos clicked, boolean bamboo) {
        var bottom = clicked;
        int count = 0;
        while (columnCell(level, bottom.below(), bamboo)) {
            if (++count >= MAX_COLUMN) return null;
            bottom = bottom.below();
        }
        var states = new LinkedHashMap<BlockPos, BlockState>();
        states.put(bottom, level.getBlockState(bottom));
        var cuts = new ArrayList<BlockPos>();
        for (var pos = bottom.above(); columnCell(level, pos, bamboo); pos = pos.above()) {
            if (cuts.size() >= MAX_COLUMN) return null;
            cuts.add(pos.immutable()); states.put(pos.immutable(), level.getBlockState(pos));
        }
        if (cuts.isEmpty()) return null;
        BlockPos primary = cuts.getFirst();
        java.util.Collections.reverse(cuts);
        return new Plan(primary, List.copyOf(cuts), java.util.Collections.unmodifiableMap(states), false);
    }
    private static boolean columnCell(Level level, BlockPos pos, boolean bamboo) {
        if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos)) return false;
        var state = level.getBlockState(pos);
        return bamboo ? state.is(Blocks.BAMBOO) : kelp(state);
    }
    private static boolean kelp(BlockState state) { return state.is(Blocks.KELP) || state.is(Blocks.KELP_PLANT); }
    private static boolean fruit(BlockState state) { return state.is(Blocks.MELON) || state.is(Blocks.PUMPKIN); }
    private static boolean stem(BlockState state) { return state.is(Blocks.ATTACHED_MELON_STEM) || state.is(Blocks.ATTACHED_PUMPKIN_STEM); }
    private static Plan fruit(Level level, BlockPos clicked, BlockState clickedState) {
        var target = stem(clickedState) ? clicked.relative(clickedState.getValue(AttachedStemBlock.FACING)) : clicked;
        if (!level.hasChunkAt(target)) return null;
        var state = level.getBlockState(target);
        if (!fruit(state)) return null;
        if (stem(clickedState) && state.is(Blocks.MELON) != clickedState.is(Blocks.ATTACHED_MELON_STEM)) return null;
        var states = new LinkedHashMap<BlockPos, BlockState>(); states.put(target, state);
        for (var direction : Direction.Plane.HORIZONTAL) {
            var pos = target.relative(direction);
            if (!level.hasChunkAt(pos)) continue;
            var neighbor = level.getBlockState(pos);
            if (neighbor.is(state.is(Blocks.MELON) ? Blocks.ATTACHED_MELON_STEM : Blocks.ATTACHED_PUMPKIN_STEM)
                    && neighbor.getValue(AttachedStemBlock.FACING) == direction.getOpposite()) states.put(pos, neighbor);
        }
        return states.size() == 1 ? null : new Plan(target, List.of(target), java.util.Collections.unmodifiableMap(states), true);
    }
    private static void radius(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        var tool = player.getItemInHand(hand);
        int radius = tool.is(RightClickHarvest.HIGH_TIER_HOES) ? 2
                : tool.is(RightClickHarvest.MID_TIER_HOES) || tool.is(RightClickHarvest.LOW_TIER_HOES) ? 1 : 0;
        boolean circle = tool.is(RightClickHarvest.HIGH_TIER_HOES) || !tool.is(RightClickHarvest.MID_TIER_HOES);
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
            if (x == 0 && z == 0 || circle && Math.abs(x) + Math.abs(z) > radius) continue;
            var pos = hit.getBlockPos().offset(x, 0, z);
            if (level.hasChunkAt(pos)) RightClickHarvest.onBlockUse(player, level, hand, hit.withPosition(pos), false);
        }
    }
}
