/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.github.ysbbbbbb.kaleidoscopecookery.block.kitchen.SteamerBlock;
import com.github.ysbbbbbb.kaleidoscopecookery.blockentity.kitchen.SteamerBlockEntity;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** Filled items originate from native placed containers; native inventory merge and game-mode Use. */
final class CookerySteamerProbe {
    private CookerySteamerProbe() { }

    static void run(MinecraftServer server, JsonObject report) {
        var level = server.overworld();
        var player = FakePlayerFactory.getMinecraft(level);
        var previousMode = player.gameMode.getGameModeForPlayer();
        var previousPosition = player.position();
        var previousShift = player.isShiftKeyDown();
        var tickets = new HashSet<ChunkPos>();
        var rows = new JsonArray(); report.add("steamerCases", rows);
        var violations = new JsonArray(); report.add("custodyViolations", violations);
        String version = net.neoforged.fml.ModList.get().getModContainerById("kaleidoscope_cookery")
                .orElseThrow().getModInfo().getVersion().toString();
        check(Set.of("1.6.0-neoforge+mc1.21.1", "1.7.0-neoforge+mc1.21.1").contains(version), "Unreviewed Cookery steamer version");
        report.addProperty("cookeryVersion", version);
        report.addProperty("scope", "Arranged native placed containers/food insertion/dropAsItem query, native Inventory.add and survival game-mode Use to combine tiers; component/count and native NBT observations. FakePlayer, no TCP, natural cooking, actual block-break/drop pickup, GUI, pixel, or full-pack claim. Custody violations are observed counterexamples, not silently accepted invariants.");
        try {
            player.setGameMode(GameType.SURVIVAL); player.setShiftKeyDown(false);
            for (int count : new int[]{1, 2}) {
                player.getInventory().clearContent(); player.getInventory().selected = 0;
                var row = new JsonObject(); rows.add(row); row.addProperty("offeredContainers", count);
                var base = new BlockPos(224 + count * 8, 90, 224);
                var resident = filled(server, base, "Resident steamer food", tickets);
                var first = filled(server, base.east(2), "Incoming steamer food", tickets);
                var second = filled(server, base.east(4), "Incoming steamer food", tickets);
                var incoming = first.dropAsItem(level).getFirst();
                var duplicate = second.dropAsItem(level).getFirst();
                check(ItemStack.matches(incoming, duplicate) && incoming.getCount() == 1, "Separately prepared containers are not equivalent");
                row.addProperty("nativeFilledMaxStack", incoming.getMaxStackSize());
                if (count > incoming.getMaxStackSize()) {
                    row.addProperty("status", "NOT_REACHABLE_BY_NATIVE_INVENTORY_STACKING"); continue;
                }
                var expectedIncomingFood = first.getItems().getFirst().copy();
                var expectedResidentFood = resident.getItems().getFirst().copy();
                var singleBefore = incoming.copy();
                check(player.getInventory().add(incoming) && incoming.isEmpty(), "Native inventory rejected first container");
                if (count == 2) check(player.getInventory().add(duplicate) && duplicate.isEmpty(), "Native inventory rejected second container");
                var held = player.getMainHandItem();
                check(ItemStack.matches(held, singleBefore.copyWithCount(count)), "Native inventory merge lost container components/count");
                player.setPos(Vec3.atCenterOf(base.north()));
                var hit = new BlockHitResult(Vec3.atCenterOf(base), Direction.UP, base, false);
                var use = player.gameMode.useItemOn(player, level, held, InteractionHand.MAIN_HAND, hit);
                row.addProperty("nativeUse", use.toString());
                row.addProperty("remainingContainers", player.getMainHandItem().getCount());
                check(level.getBlockEntity(base) instanceof SteamerBlockEntity, "Native Use removed the target steamer");
                var after = (SteamerBlockEntity) level.getBlockEntity(base);
                row.addProperty("halfAfter", after.getBlockState().getValue(SteamerBlock.HALF));
                var slots = new JsonArray(); row.add("afterSlots", slots);
                int residentCount = 0, incomingCount = 0;
                for (int slot = 0; slot < 8; slot++) {
                    var stack = after.getItems().get(slot);
                    var entry = new JsonObject(); entry.addProperty("slot", slot);
                    entry.addProperty("stack", stack.toString());
                    entry.addProperty("residentComponents", ItemStack.isSameItemSameComponents(stack, expectedResidentFood));
                    entry.addProperty("incomingComponents", ItemStack.isSameItemSameComponents(stack, expectedIncomingFood)); slots.add(entry);
                    if (ItemStack.isSameItemSameComponents(stack, expectedResidentFood)) residentCount += stack.getCount();
                    if (ItemStack.isSameItemSameComponents(stack, expectedIncomingFood)) incomingCount += stack.getCount();
                }
                row.addProperty("residentFoodAfter", residentCount); row.addProperty("incomingFoodAfter", incomingCount);
                var saved = after.saveWithoutMetadata(level.registryAccess());
                var restored = new SteamerBlockEntity(base, after.getBlockState()); restored.setLevel(level);
                restored.loadWithComponents(saved, level.registryAccess());
                for (int slot = 0; slot < 8; slot++) check(ItemStack.matches(after.getItems().get(slot), restored.getItems().get(slot)), "Native NBT changed steamer slot " + slot);
                row.addProperty("nativeNbtRoundtrip", true);
                check(!after.getBlockState().getValue(SteamerBlock.HALF), "Native Use did not combine two tiers");
                check(ItemStack.matches(player.getMainHandItem(), singleBefore.copyWithCount(count - 1)), "Native Use container debit/components differ");
                boolean conserved = residentCount == 4 && incomingCount == 4;
                row.addProperty("foodConserved", conserved);
                row.addProperty("status", conserved ? "CONSERVED" : "OBSERVED_CUSTODY_VIOLATION");
                if (!conserved) violations.add("filled-containers-" + count);
            }
            report.addProperty("nativeControlsCompleted", true);
        } finally {
            player.getInventory().clearContent(); player.setGameMode(previousMode);
            player.setShiftKeyDown(previousShift); player.setPos(previousPosition);
            for (var chunk : tickets) level.setChunkForced(chunk.x, chunk.z, false);
            report.addProperty("fixtureTicketsReleased", tickets.stream().noneMatch(chunk -> level.getForcedChunks().contains(chunk.toLong())));
        }
    }

    private static SteamerBlockEntity filled(MinecraftServer server, BlockPos pos, String name, Set<ChunkPos> tickets) {
        var level = server.overworld(); var chunk = new ChunkPos(pos);
        if (tickets.add(chunk)) level.setChunkForced(chunk.x, chunk.z, true);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("kaleidoscope_cookery:steamer"));
        check(block instanceof SteamerBlock, "Native steamer block absent");
        level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(SteamerBlock.HALF, true));
        check(level.getBlockEntity(pos) instanceof SteamerBlockEntity, "Native steamer entity absent");
        var steamer = (SteamerBlockEntity) level.getBlockEntity(pos);
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse("kaleidoscope_cookery:raw_dough"));
        check(item != Items.AIR, "Native raw dough absent");
        var offer = new ItemStack(item, 5); offer.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        var expected = offer.copyWithCount(1);
        check(steamer.placeFood(level, FakePlayerFactory.getMinecraft(level), offer), "Native steamer refused ordinary dough");
        check(ItemStack.matches(offer, expected), "Native steamer did not debit four dough");
        for (int slot = 0; slot < 8; slot++) check(ItemStack.matches(steamer.getItems().get(slot), slot < 4 ? expected : ItemStack.EMPTY), "Arranged steamer contents differ");
        return steamer;
    }

    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
