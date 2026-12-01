/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.github.ysbbbbbb.kaleidoscopecookery.block.decoration.CandiedSkewerBlock;
import com.github.ysbbbbbb.kaleidoscopecookery.item.CandiedSkewerItem;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/** Actual native placement, stacking, retrieval, and mining; observes committed drops without cancellation. */
final class CookerySkewerProbe {
    private final ServerLevel level;
    private final FakePlayer player;
    private final JsonArray rows = new JsonArray();
    private final Set<ChunkPos> tickets = new HashSet<>();
    private final List<ItemEntity> drops = new ArrayList<>();
    private BlockPos observedPos;
    private int uses;

    private CookerySkewerProbe(MinecraftServer server) {
        level = server.overworld(); player = FakePlayerFactory.getMinecraft(level);
    }

    static void run(MinecraftServer server, JsonObject report) {
        var context = new CookerySkewerProbe(server);
        var player = context.player;
        var mode = player.gameMode.getGameModeForPlayer(); var position = player.position();
        boolean shift = player.isShiftKeyDown(); float yaw = player.getYRot(), pitch = player.getXRot();
        Consumer<EntityJoinLevelEvent> observer = event -> {
            if (context.observedPos != null && event.getLevel() == context.level && event.getEntity() instanceof ItemEntity item
                    && item.position().distanceToSqr(Vec3.atCenterOf(context.observedPos)) < 16) context.drops.add(item);
        };
        report.add("skewerCases", context.rows);
        report.addProperty("scope", "Arranged native candied items, survival/Creative FakePlayer game-mode Use and mining, all placement faces, Sneak gates, native count limits, empty-hand retrieval, wrong-item live drops, offhand refusal, held/default-item components and unrelated cargo. Drop observer never cancels events and requires actual level entity identity. No physical input, TCP, food consumption, weapon effects, attraction/pathfinding, rendering or disk claim.");
        NeoForge.EVENT_BUS.addListener(observer);
        try {
            String version = net.neoforged.fml.ModList.get().getModContainerById("kaleidoscope_cookery").orElseThrow().getModInfo().getVersion().toString();
            check(version.equals("1.7.0-neoforge+mc1.21.1"), "Unreviewed native skewer version");
            report.addProperty("cookeryVersion", version);
            check(context.level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS), "Native block-drop fixture rule disabled");
            var items = BuiltInRegistries.ITEM.stream().filter(item -> item instanceof CandiedSkewerItem).toList();
            var ids = new HashSet<String>();
            for (var item : items) ids.add(BuiltInRegistries.ITEM.getKey(item).getPath());
            check(ids.equals(Set.of("candied_apple_skewer", "candied_chorus_fruit_skewer", "candied_glow_berry_skewer", "candied_sweet_berry_skewer", "candied_caterpillar_skewer")), "Native candied item roster differs");
            for (var item : items) {
                var skewer = (CandiedSkewerItem) item;
                context.placement(skewer, Direction.UP, GameType.SURVIVAL, false, false);
                context.placement(skewer, Direction.UP, GameType.SURVIVAL, true, true);
                for (var face : Direction.values()) context.placement(skewer, face, GameType.SURVIVAL, true, false);
                for (var face : List.of(Direction.UP, Direction.EAST)) {
                    context.placement(skewer, face, GameType.CREATIVE, true, false);
                    context.transactions(skewer, face, GameType.SURVIVAL, false);
                    context.transactions(skewer, face, GameType.CREATIVE, false);
                    context.transactions(skewer, face, GameType.SURVIVAL, true);
                }
            }
            check(context.rows.size() == 80, "Native skewer case roster differs");
            report.addProperty("nativeUses", context.uses);
            report.addProperty("nativeControlsCompleted", true);
        } finally {
            context.observedPos = null; NeoForge.EVENT_BUS.unregister(observer);
            for (var entity : context.drops) entity.discard();
            report.addProperty("ownedDropEntitiesRetired", context.drops.stream().allMatch(entity -> entity.isRemoved() && context.level.getEntity(entity.getUUID()) == null));
            player.getInventory().clearContent(); player.setGameMode(mode); player.setShiftKeyDown(shift);
            player.setPos(position); player.setYRot(yaw); player.setXRot(pitch);
            for (var chunk : context.tickets) context.level.setChunkForced(chunk.x, chunk.z, false);
            report.addProperty("fixtureTicketsReleased", context.tickets.stream().noneMatch(chunk -> context.level.getForcedChunks().contains(chunk.toLong())));
        }
    }

    private void placement(CandiedSkewerItem item, Direction face, GameType mode, boolean shift, boolean blocked) {
        var row = begin(item, face, mode, "placement"); row.addProperty("secondaryUse", shift); row.addProperty("blocked", blocked);
        var support = support(rows.size(), face); var target = support.relative(face);
        if (blocked) level.setBlockAndUpdate(target, Blocks.STONE.defaultBlockState());
        var held = prepare(item, mode); var before = held.copy(); player.setShiftKeyDown(shift);
        int beforeDrops = drops.size(); String result = use(support, face, InteractionHand.MAIN_HAND);
        boolean expected = shift && !blocked && face != Direction.DOWN;
        row.addProperty("nativeUse", result); row.addProperty("stateAfter", level.getBlockState(target).toString());
        if (expected) {
            var state = placed(item, target, face);
            check(state.getValue(((CandiedSkewerBlock) state.getBlock()).getCountProperty()) == 1, "New skewer count differs");
            var expectedHeld = before.copyWithCount(before.getCount() - (mode == GameType.CREATIVE ? 0 : 1));
            check(player.getMainHandItem() == held && ItemStack.matches(held, expectedHeld), "Placement debit/held identity/components differ");
        } else {
            check(blocked ? level.getBlockState(target).is(Blocks.STONE) : level.getBlockState(target).isAir(), "Refused placement changed destination");
            check(player.getMainHandItem() == held && ItemStack.matches(held, before), "Refused placement changed held item");
        }
        check(level.getBlockState(support).is(Blocks.STONE), "Placement changed support");
        check(drops.size() == beforeDrops, "Placement unexpectedly published a loose item");
        cargo(); row.addProperty("placed", expected); row.addProperty("heldAfter", held.getCount()); row.addProperty("status", "PASS");
    }

    private void transactions(CandiedSkewerItem item, Direction face, GameType mode, boolean mining) {
        var row = begin(item, face, mode, mining ? "native-mining" : "stack-and-retrieve");
        var support = support(rows.size(), face); var target = support.relative(face);
        var held = prepare(item, mode); player.setShiftKeyDown(true);
        use(support, face, InteractionHand.MAIN_HAND);
        var state = placed(item, target, face); var block = (CandiedSkewerBlock) state.getBlock();
        int max = block.getMaxCount(); check(max > 0 && max <= held.getMaxStackSize(), "Unreviewed skewer count budget");
        row.addProperty("nativeMaxCount", max); row.addProperty("block", BuiltInRegistries.BLOCK.getKey(block).toString());
        player.setShiftKeyDown(false);
        for (int count = 1; count < max; count++) {
            var before = held.copy(); int beforeDrops = drops.size(); use(target, Direction.UP, InteractionHand.MAIN_HAND);
            check(level.getBlockState(target).getValue(block.getCountProperty()) == count + 1, "Native refill did not add exactly one");
            check(player.getMainHandItem() == held && ItemStack.matches(held, before.copyWithCount(before.getCount() - (mode == GameType.CREATIVE ? 0 : 1))), "Native refill debit/components differ");
            check(drops.size() == beforeDrops, "Refill unexpectedly published a loose item");
            cargo();
        }
        var full = level.getBlockState(target); var fullHeld = held.copy();
        int fullDrops = drops.size(); use(target, Direction.UP, InteractionHand.MAIN_HAND);
        check(full.equals(level.getBlockState(target)) && player.getMainHandItem() == held && ItemStack.matches(held, fullHeld), "Full block accepted another item");
        check(drops.size() == fullDrops, "Full refusal unexpectedly published a loose item");
        var queried = Block.getDrops(full, level, target, null, player, held);
        check(queried.size() == 1 && ItemStack.matches(queried.getFirst(), new ItemStack(item, max)), "Native drop query quantity/components differ");
        row.addProperty("fullRefused", true); row.addProperty("nativeDropQueryCount", max);
        if (mining) {
            int start = drops.size(); observedPos = target;
            boolean accepted;
            try { accepted = player.gameMode.destroyBlock(target); } finally { observedPos = null; }
            check(accepted && level.getBlockState(target).isAir(), "Native mining did not remove block");
            check(published(start, item) == max, "Native mining live drop count differs");
            check(player.getMainHandItem() == held && ItemStack.matches(held, fullHeld), "Native mining changed held food");
            cargo(); row.addProperty("committedDropCount", max); row.addProperty("status", "PASS"); return;
        }
        var wrong = new ItemStack(Items.STICK); player.setItemInHand(InteractionHand.MAIN_HAND, wrong);
        var off = new ItemStack(item, 2); player.setItemInHand(InteractionHand.OFF_HAND, off);
        int offDrops = drops.size(); observedPos = target;
        try { use(target, Direction.UP, InteractionHand.OFF_HAND); } finally { observedPos = null; }
        check(full.equals(level.getBlockState(target)) && player.getMainHandItem() == wrong && ItemStack.matches(wrong, new ItemStack(Items.STICK))
                && player.getOffhandItem() == off && ItemStack.matches(off, new ItemStack(item, 2)) && drops.size() == offDrops, "Offhand interaction changed block or inventory");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY); player.setItemInHand(InteractionHand.MAIN_HAND, held);
        parkMain(); int inventoryBefore = inventoryCount(item), count = max;
        use(target, Direction.UP, InteractionHand.MAIN_HAND); count--;
        check(inventoryCount(item) == inventoryBefore + 1, "Empty-hand retrieval did not give exactly one");
        remaining(target, block, count); parkMain();
        player.setItemInHand(InteractionHand.MAIN_HAND, wrong);
        int start = drops.size(); observedPos = target;
        try { use(target, Direction.UP, InteractionHand.MAIN_HAND); } finally { observedPos = null; }
        count--;
        check(published(start, item) == 1, "Wrong-item retrieval did not publish exactly one live food item");
        check(player.getMainHandItem() == wrong && ItemStack.matches(wrong, new ItemStack(Items.STICK)), "Wrong-item retrieval altered held item");
        remaining(target, block, count); parkMain();
        while (count > 0) {
            int before = inventoryCount(item); use(target, Direction.UP, InteractionHand.MAIN_HAND); count--;
            check(inventoryCount(item) == before + 1, "Repeated empty-hand retrieval quantity differs");
            remaining(target, block, count); parkMain(); cargo();
        }
        check(inventoryCount(item) - inventoryBefore + published(start, item) == max, "Retrieval lost or duplicated native items");
        cargo(); row.addProperty("offhandRefused", true); row.addProperty("inventoryGain", max - 1);
        row.addProperty("committedDropCount", 1); row.addProperty("emptyBlockRemoved", true); row.addProperty("status", "PASS");
    }

    private JsonObject begin(Item item, Direction face, GameType mode, String action) {
        var row = new JsonObject(); rows.add(row); row.addProperty("case", action);
        row.addProperty("item", BuiltInRegistries.ITEM.getKey(item).toString()); row.addProperty("face", face.getName());
        row.addProperty("gameMode", mode.getName()); row.addProperty("status", "RUNNING"); return row;
    }
    private BlockPos support(int index, Direction face) {
        var support = new BlockPos(672 + index * 4, 90, 672); var target = support.relative(face);
        for (var pos : List.of(support, target)) { var chunk = new ChunkPos(pos); if (tickets.add(chunk)) level.setChunkForced(chunk.x, chunk.z, true); }
        level.setBlockAndUpdate(target, Blocks.AIR.defaultBlockState()); level.setBlockAndUpdate(support, Blocks.STONE.defaultBlockState()); return support;
    }
    private ItemStack prepare(Item item, GameType mode) {
        player.getInventory().clearContent(); player.getInventory().selected = 0; player.setGameMode(mode);
        player.setYRot(90); player.setXRot(0); var held = new ItemStack(item, item.getDefaultMaxStackSize());
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        var cargo = new ItemStack(Items.STONE, 7); cargo.set(DataComponents.CUSTOM_NAME, Component.literal("Unrelated skewer cargo"));
        player.getInventory().setItem(8, cargo); return held;
    }
    private String use(BlockPos pos, Direction face, InteractionHand hand) {
        uses++; player.setPos(Vec3.atCenterOf(pos.north()));
        var previous = observedPos; if (observedPos == null) observedPos = pos;
        try {
            return player.gameMode.useItemOn(player, level, player.getItemInHand(hand), hand,
                    new BlockHitResult(Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5)), face, pos, false)).toString();
        } finally { observedPos = previous; }
    }
    private BlockState placed(CandiedSkewerItem item, BlockPos pos, Direction face) {
        var state = level.getBlockState(pos);
        check(state.getBlock() instanceof CandiedSkewerBlock, "Native skewer placement absent");
        var block = (CandiedSkewerBlock) state.getBlock(); check(block.getItem().get() == item, "Placed skewer belongs to different item");
        check((face == Direction.UP) == (block == item.getBlock()), "Upright/side owner differs");
        check(state.getValue(HorizontalDirectionalBlock.FACING) == (face == Direction.UP ? player.getDirection().getOpposite() : face), "Native placement facing differs"); return state;
    }
    private void remaining(BlockPos pos, CandiedSkewerBlock block, int count) {
        check(count == 0 ? level.getBlockState(pos).isAir() : level.getBlockState(pos).is(block) && level.getBlockState(pos).getValue(block.getCountProperty()) == count, "Native retrieval block count differs");
    }
    private int published(int first, Item item) {
        int count = 0;
        for (var entity : drops.subList(first, drops.size())) {
            check(!entity.isRemoved() && level.getEntity(entity.getUUID()) == entity, "Drop event did not commit a live native entity");
            check(ItemStack.isSameItemSameComponents(entity.getItem(), new ItemStack(item)), "Drop native item/components differ"); count += entity.getItem().getCount();
        }
        return count;
    }
    private int inventoryCount(Item item) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            var stack = player.getInventory().getItem(slot);
            if (stack.is(item)) { check(ItemStack.isSameItemSameComponents(stack, new ItemStack(item)), "Inventory food components differ"); count += stack.getCount(); }
        }
        return count;
    }
    private void parkMain() {
        var held = player.getMainHandItem(); if (held.isEmpty()) return;
        for (int slot = 9; slot < 36; slot++) if (player.getInventory().getItem(slot).isEmpty()) {
            player.getInventory().setItem(slot, held); player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY); return;
        }
        throw new AssertionError("Owned empty-hand fixture has no parking slot");
    }
    private void cargo() {
        var expected = new ItemStack(Items.STONE, 7); expected.set(DataComponents.CUSTOM_NAME, Component.literal("Unrelated skewer cargo"));
        check(ItemStack.matches(player.getInventory().getItem(8), expected), "Native skewer action changed unrelated cargo");
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
