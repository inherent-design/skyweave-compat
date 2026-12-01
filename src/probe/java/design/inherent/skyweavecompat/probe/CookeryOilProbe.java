/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.github.ysbbbbbb.kaleidoscopecookery.block.kitchen.EnamelBasinBlock;
import com.github.ysbbbbbb.kaleidoscopecookery.block.kitchen.PotBlock;
import com.github.ysbbbbbb.kaleidoscopecookery.block.kitchen.StoveBlock;
import com.github.ysbbbbbb.kaleidoscopecookery.blockentity.kitchen.PotBlockEntity;
import com.github.ysbbbbbb.kaleidoscopecookery.item.KitchenShovelItem;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** Native block/game-mode interactions; the explicit probe input adds only a plural-tag tool. */
final class CookeryOilProbe {
    private CookeryOilProbe() { }

    static void run(MinecraftServer server, JsonObject report) {
        var level = server.overworld();
        var player = FakePlayerFactory.getMinecraft(level);
        var previousMode = player.gameMode.getGameModeForPlayer();
        var previousPosition = player.position();
        var previousShift = player.isShiftKeyDown();
        var tickets = new HashSet<ChunkPos>();
        var rows = new JsonArray(); report.add("oilCases", rows);
        String version = net.neoforged.fml.ModList.get().getModContainerById("kaleidoscope_cookery")
                .orElseThrow().getModInfo().getVersion().toString();
        check(Set.of("1.6.0-neoforge+mc1.21.1", "1.7.0-neoforge+mc1.21.1").contains(version), "Unreviewed Cookery oil version");
        boolean native17 = version.equals("1.7.0-neoforge+mc1.21.1");
        var originalTool = BuiltInRegistries.ITEM.get(id("kitchen_shovel"));
        check(originalTool instanceof KitchenShovelItem, "Native kitchen shovel absent");
        var plural = TagKey.create(Registries.ITEM, id("kitchen_shovels"));
        var singular = TagKey.create(Registries.ITEM, id("kitchen_shovel"));
        check(new ItemStack(originalTool).is(plural) && new ItemStack(originalTool).is(singular), "Original shovel tags differ");
        check(new ItemStack(Items.WOODEN_SHOVEL).is(plural) && !new ItemStack(Items.WOODEN_SHOVEL).is(singular), "Missing explicit plural-only wooden shovel fixture input");
        check(!new ItemStack(Items.IRON_SHOVEL).is(plural) && !new ItemStack(Items.IRON_SHOVEL).is(singular), "Negative tool unexpectedly tagged");
        report.addProperty("cookeryVersion", version);
        report.addProperty("scope", "Arranged lit/unlit native blocks and component-bearing tools; actual survival FakePlayer game-mode Use. Explicit resource input adds wooden shovel only to plural kitchen_shovels; singular serving tag remains unchanged. Checks oil conservation/refusals, native held identity/count/components, survival stove wear and actual stove placement. No recipe/cooking cadence, serving, natural input, TCP, rendering, disk or whole migration claim.");
        var tools = java.util.List.of(originalTool, Items.WOODEN_SHOVEL, Items.IRON_SHOVEL);
        try {
            player.setGameMode(GameType.SURVIVAL); player.setShiftKeyDown(false);
            // Observe the new native placement default without forcing the placed LIT value.
            var placement = position(level, rows.size(), tickets);
            var offered = new ItemStack(item("stove"));
            var cargo = prepare(player, offered);
            var placed = use(level, player, placement.below(), InteractionHand.MAIN_HAND);
            check(level.getBlockState(placement).getBlock() instanceof StoveBlock, "Native stove item did not place");
            check(level.getBlockState(placement).getValue(StoveBlock.LIT) == native17, "Native stove placement default differs");
            check(player.getMainHandItem().isEmpty(), "Survival stove placement did not debit one");
            check(ItemStack.matches(player.getInventory().getItem(8), cargo), "Stove placement changed cargo");
            var placedRow = new JsonObject(); rows.add(placedRow);
            placedRow.addProperty("case", "native-stove-placement"); placedRow.addProperty("result", placed);
            placedRow.addProperty("lit", level.getBlockState(placement).getValue(StoveBlock.LIT));
            placedRow.addProperty("status", "PASS");

            for (var tool : tools) {
                boolean accepts = tool == originalTool || (native17 && tool == Items.WOODEN_SHOVEL);
                for (boolean heat : new boolean[]{false, true}) for (boolean oil : new boolean[]{false, true}) {
                    var pos = position(level, rows.size(), tickets);
                    level.setBlockAndUpdate(pos.below(), block("stove").defaultBlockState().setValue(StoveBlock.LIT, heat));
                    level.setBlockAndUpdate(pos, block("pot").defaultBlockState().setValue(PotBlock.HAS_OIL, false));
                    check(level.getBlockEntity(pos) instanceof PotBlockEntity, "Native pot absent");
                    var pot = (PotBlockEntity) level.getBlockEntity(pos);
                    check(pot.hasHeatSource(level) == heat, "Arranged heat differs from native owner");
                    var held = tool(tool, oil); var before = held.copy(); cargo = prepare(player, held);
                    var saved = pot.saveWithoutMetadata(level.registryAccess());
                    String result = use(level, player, pos, InteractionHand.MAIN_HAND);
                    boolean accepted = accepts && heat && oil;
                    check(level.getBlockState(pos).getValue(PotBlock.HAS_OIL) == accepted, "Pot oil admission differs");
                    check(KitchenShovelItem.hasOil(held) == (oil && !accepted), "Pot oil debit differs");
                    verifyTool(player, held, before, cargo, oil && !accepted, 0);
                    if (!accepted) check(saved.equals(pot.saveWithoutMetadata(level.registryAccess())), "Refused pot changed native saved state");
                    var row = row(rows, "pot", tool, result); row.addProperty("heat", heat);
                    row.addProperty("oilBefore", oil); row.addProperty("accepted", accepted);
                    row.addProperty("potHasOil", accepted); row.addProperty("oilAfter", KitchenShovelItem.hasOil(held));
                }
                for (int count : new int[]{0, 1, 31, 32}) for (boolean oil : new boolean[]{false, true}) {
                    var pos = position(level, rows.size(), tickets);
                    level.setBlockAndUpdate(pos, block("enamel_basin").defaultBlockState()
                            .setValue(EnamelBasinBlock.HAS_LID, false).setValue(EnamelBasinBlock.OIL_COUNT, count));
                    var held = tool(tool, oil); var before = held.copy(); cargo = prepare(player, held);
                    BlockState beforeState = level.getBlockState(pos);
                    String result = use(level, player, pos, InteractionHand.MAIN_HAND);
                    boolean accepted = accepts && (oil ? count < 32 : count > 0);
                    int after = count + (accepted ? (oil ? 1 : -1) : 0);
                    boolean heldOil = accepted ? !oil : oil;
                    check(level.getBlockState(pos).getValue(EnamelBasinBlock.OIL_COUNT) == after, "Basin native oil count differs");
                    check(KitchenShovelItem.hasOil(held) == heldOil, "Basin held oil differs");
                    check(!level.getBlockState(pos).getValue(EnamelBasinBlock.HAS_LID), "Oil exchange changed the open basin lid");
                    check(count + (oil ? 1 : 0) == after + (heldOil ? 1 : 0), "Basin exchange lost or created oil");
                    verifyTool(player, held, before, cargo, heldOil, 0);
                    if (!accepted) check(beforeState.equals(level.getBlockState(pos)), "Refused basin changed block state");
                    var row = row(rows, "basin", tool, result); row.addProperty("countBefore", count);
                    row.addProperty("oilBefore", oil); row.addProperty("accepted", accepted);
                    row.addProperty("countAfter", after); row.addProperty("oilAfter", heldOil);
                    row.addProperty("lidBefore", beforeState.getValue(EnamelBasinBlock.HAS_LID));
                    row.addProperty("lidAfter", level.getBlockState(pos).getValue(EnamelBasinBlock.HAS_LID));
                }
                for (boolean oil : new boolean[]{false, true}) {
                    var pos = position(level, rows.size(), tickets);
                    level.setBlockAndUpdate(pos, block("stove").defaultBlockState().setValue(StoveBlock.LIT, true));
                    var held = tool(tool, oil); var before = held.copy(); cargo = prepare(player, held);
                    String result = use(level, player, pos, InteractionHand.MAIN_HAND);
                    check(!level.getBlockState(pos).getValue(StoveBlock.LIT), "Native shovel did not extinguish stove");
                    boolean heldOil = oil && !accepts;
                    verifyTool(player, held, before, cargo, heldOil, 1);
                    var row = row(rows, "stove-extinguish", tool, result); row.addProperty("oilBefore", oil);
                    row.addProperty("oilAfter", heldOil); row.addProperty("survivalDamage", 1);
                }
            }
            // The pot's explicit offhand gate is separate from its heat/oil admission.
            var pos = position(level, rows.size(), tickets);
            level.setBlockAndUpdate(pos.below(), block("stove").defaultBlockState().setValue(StoveBlock.LIT, true));
            level.setBlockAndUpdate(pos, block("pot").defaultBlockState().setValue(PotBlock.HAS_OIL, false));
            var held = tool(originalTool, true); var before = held.copy(); cargo = prepare(player, new ItemStack(Items.STICK));
            player.setItemInHand(InteractionHand.OFF_HAND, held);
            var main = player.getMainHandItem().copy();
            String offhandResult = use(level, player, pos, InteractionHand.OFF_HAND);
            check(!level.getBlockState(pos).getValue(PotBlock.HAS_OIL), "Offhand oiled pot despite native gate");
            check(player.getOffhandItem() == held && ItemStack.matches(held, before), "Offhand refusal changed tool");
            check(ItemStack.matches(player.getMainHandItem(), main) && ItemStack.matches(player.getInventory().getItem(8), cargo), "Offhand refusal changed other inventory");
            row(rows, "pot-offhand-refusal", originalTool, offhandResult);
            check(rows.size() == 44, "Oil case roster differs");
            report.addProperty("nativeControlsCompleted", true);
        } finally {
            player.getInventory().clearContent(); player.setGameMode(previousMode);
            player.setShiftKeyDown(previousShift); player.setPos(previousPosition);
            for (var chunk : tickets) level.setChunkForced(chunk.x, chunk.z, false);
            report.addProperty("fixtureTicketsReleased", tickets.stream().noneMatch(chunk -> level.getForcedChunks().contains(chunk.toLong())));
        }
    }

    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("kaleidoscope_cookery", path); }
    private static Block block(String path) { var result = BuiltInRegistries.BLOCK.get(id(path)); check(result != Blocks.AIR, "Missing native block " + path); return result; }
    private static Item item(String path) { var result = BuiltInRegistries.ITEM.get(id(path)); check(result != Items.AIR, "Missing native item " + path); return result; }
    private static ItemStack tool(Item item, boolean oil) {
        var stack = new ItemStack(item); stack.set(DataComponents.CUSTOM_NAME, Component.literal("Native oil fixture tool"));
        stack.setDamageValue(3); KitchenShovelItem.setHasOil(stack, oil); return stack;
    }
    private static ItemStack prepare(FakePlayer player, ItemStack held) {
        player.getInventory().clearContent(); player.getInventory().selected = 0; player.setItemInHand(InteractionHand.MAIN_HAND, held);
        var cargo = new ItemStack(Items.STONE, 7); cargo.set(DataComponents.CUSTOM_NAME, Component.literal("Unrelated oil fixture cargo"));
        player.getInventory().setItem(8, cargo.copy()); return cargo;
    }
    private static BlockPos position(ServerLevel level, int index, Set<ChunkPos> tickets) {
        var pos = new BlockPos(416 + index * 4, 90, 416); var chunk = new ChunkPos(pos);
        if (tickets.add(chunk)) level.setChunkForced(chunk.x, chunk.z, true);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState()); return pos;
    }
    private static String use(ServerLevel level, FakePlayer player, BlockPos pos, InteractionHand hand) {
        player.setPos(Vec3.atCenterOf(pos.north()));
        return player.gameMode.useItemOn(player, level, player.getItemInHand(hand), hand,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)).toString();
    }
    private static void verifyTool(FakePlayer player, ItemStack held, ItemStack before, ItemStack cargo, boolean oil, int damage) {
        var expected = before.copy(); KitchenShovelItem.setHasOil(expected, oil); expected.setDamageValue(before.getDamageValue() + damage);
        check(player.getMainHandItem() == held && ItemStack.matches(held, expected), "Native action changed tool identity/count/unrelated components or wear");
        check(ItemStack.matches(player.getInventory().getItem(8), cargo), "Native action changed unrelated cargo");
    }
    private static JsonObject row(JsonArray rows, String action, Item tool, String result) {
        var row = new JsonObject(); rows.add(row); row.addProperty("case", action);
        row.addProperty("tool", BuiltInRegistries.ITEM.getKey(tool).toString()); row.addProperty("nativeUse", result);
        row.addProperty("status", "PASS"); row.addProperty("heldIdentityComponentsAndCargoExact", true); return row;
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
