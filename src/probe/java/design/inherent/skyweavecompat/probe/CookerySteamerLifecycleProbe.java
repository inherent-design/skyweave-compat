/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.github.ysbbbbbb.kaleidoscopecookery.block.kitchen.SteamerBlock;
import com.github.ysbbbbbb.kaleidoscopecookery.blockentity.kitchen.SteamerBlockEntity;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Original game-mode actions and real drop entities; pickup uses the original collision callback explicitly. */
final class CookerySteamerLifecycleProbe {
    private final ServerLevel level;
    private final ServerPlayer player;
    private final SteamerBlockEntity lower, upper;
    private final ItemStack food;
    private final boolean repaired;
    private final JsonObject report;
    private final JsonArray actions = new JsonArray();
    private final List<ItemEntity> drops = new ArrayList<>();
    private ItemStack portable;
    private int breakTick;

    CookerySteamerLifecycleProbe(ServerLevel level, ServerPlayer player, SteamerBlockEntity lower,
            SteamerBlockEntity upper, ItemStack food, boolean repaired, JsonObject report) {
        this.level = level; this.player = player; this.lower = lower; this.upper = upper;
        this.food = food.copy(); this.repaired = repaired; this.report = report;
        report.addProperty("expectedRemainingContentsConserved", repaired); report.add("actions", actions);
    }

    void begin() {
        selectEmptyHand();
        player.setShiftKeyDown(false); use(upper.getBlockPos(), "take-cooked-upper-food");
        check(foodInInventory() == 4 && upper.getItems().stream().allMatch(ItemStack::isEmpty), "Native upper food retrieval differs");
        check(level.getBlockEntity(upper.getBlockPos()) == upper && upper.getBlockState().getValue(SteamerBlock.HAS_LID), "Lidded empty upper owner was retired unexpectedly");
        selectEmptyHand(); player.setShiftKeyDown(true); use(upper.getBlockPos(), "open-empty-upper-lid");
        check(!level.getBlockState(upper.getBlockPos()).getValue(SteamerBlock.HAS_LID), "Native empty-hand secondary Use did not open lid");
        player.setShiftKeyDown(false); use(upper.getBlockPos(), "retrieve-empty-upper-half");
        check(level.getBlockState(upper.getBlockPos()).isAir() && level.getBlockEntity(upper.getBlockPos()) == null && upper.isRemoved(), "Native empty upper half did not retire");
        check(foodInInventory() == 4 && emptyContainers() == 1, "Native empty tier retrieval changed food/container count");
        var volume = new AABB(lower.getBlockPos()).inflate(2);
        check(level.getEntitiesOfClass(ItemEntity.class, volume).isEmpty(), "Unrelated item entity in controlled break volume");
        int[] progress = Arrays.copyOf(lower.getCookingProgress(), 4);
        int[] times = Arrays.copyOf(lower.getCookingTime(), 4);
        selectEmptyHand(); player.setPos(Vec3.atCenterOf(lower.getBlockPos().north()));
        check(player.gameMode.destroyBlock(lower.getBlockPos()), "Original game-mode full steamer break refused");
        check(level.getBlockState(lower.getBlockPos()).isAir() && level.getBlockEntity(lower.getBlockPos()) == null && lower.isRemoved(), "Native filled lower owner did not retire");
        drops.addAll(level.getEntitiesOfClass(ItemEntity.class, volume));
        check(drops.size() == 2 && drops.stream().allMatch(e -> e.getItem().getCount() == 1), "Native full steamer break did not create two real half drops");
        var dropRows = new JsonArray(); report.add("nativeBreakDrops", dropRows);
        for (var drop : drops) {
            var stack = drop.getItem(); var data = stack.get(DataComponents.BLOCK_ENTITY_DATA);
            check(data != null, "Native filled drop lost block-entity data");
            var tag = data.copyTag();
            check(Arrays.equals(tag.getIntArray("CookingProgress"), progress) && Arrays.equals(tag.getIntArray("CookingTime"), times), "Native drop changed split cooking progress/times");
            var loaded = new SteamerBlockEntity(lower.getBlockPos(), lower.getBlockState().setValue(SteamerBlock.HALF, true)); loaded.setLevel(level); loaded.loadWithComponents(tag, level.registryAccess());
            check(foodSlots(loaded) == 4, "Native split drop lost cooked food");
            var row = new JsonObject(); row.addProperty("entity", drop.getUUID().toString()); row.addProperty("stack", stack.save(level.registryAccess()).toString()); dropRows.add(row);
        }
        portable = drops.getFirst().getItem().copy();
        check(ItemStack.matches(portable, drops.getLast().getItem()), "Native split drops are not independently equal merge inputs");
        breakTick = level.getServer().getTickCount(); report.addProperty("nativeBreakTick", breakTick);
    }

    boolean tick() {
        int elapsed = level.getServer().getTickCount() - breakTick;
        check(elapsed <= 30, "Native dropped-item pickup window exceeded30 ordinary ticks");
        if (elapsed < 12) return false;
        var live = drops.stream().filter(e -> !e.isRemoved()).toList();
        check(live.stream().mapToInt(e -> e.getItem().getCount()).sum() == 2, "Real native drops lost container count before pickup");
        for (var entity : live) {
            check(ItemStack.isSameItemSameComponents(entity.getItem(), portable), "Native item-entity merge changed filled components");
            player.setPos(entity.position()); entity.playerTouch(player);
        }
        check(drops.stream().allMatch(Entity::isRemoved), "Original native item pickup did not retire all drop entities");
        int selected = -1;
        for (int slot = 0; slot < player.getInventory().items.size(); slot++) {
            var stack = player.getInventory().getItem(slot);
            if (ItemStack.isSameItemSameComponents(stack, portable)) { check(selected == -1 && stack.getCount() == 2, "Native pickup did not merge the two filled containers"); selected = slot; }
        }
        check(selected >= 0 && selected < 9, "Merged native filled item missing from controlled hotbar");
        player.getInventory().selected = selected;
        var held = player.getMainHandItem(); var before = held.copy();
        report.addProperty("nativePickupDelayTicks", elapsed); report.addProperty("nativePickupCallbacks", live.size()); report.addProperty("mergedHeldBefore", before.save(level.registryAccess()).toString());
        var firstBase = new BlockPos(387, 98, 386); var secondBase = new BlockPos(391, 98, 386);
        use(firstBase, "place-first-picked-up-half");
        check(player.getMainHandItem() == held && held.getCount() == 1, "First placement changed original held identity/debit");
        check(level.getBlockEntity(firstBase.above()) instanceof SteamerBlockEntity, "First native replacement steamer missing");
        var first = (SteamerBlockEntity) level.getBlockEntity(firstBase.above());
        check(first.getBlockState().getValue(SteamerBlock.HALF) && foodSlots(first) == 4, "First native placement lost cooked food");
        boolean conserved = ItemStack.matches(held, before.copyWithCount(1));
        report.addProperty("remainingComponentsConserved", conserved); report.addProperty("remainingAfterFirstPlace", held.save(level.registryAccess()).toString());
        if (repaired) check(conserved, "Repaired remaining native filled item lost components");
        else check(!conserved && !held.has(DataComponents.BLOCK_ENTITY_DATA), "Expected original remaining-item data loss was not reproduced");
        use(secondBase, "place-surviving-half");
        check(player.getMainHandItem().isEmpty(), "Second native placement did not debit surviving container");
        check(level.getBlockEntity(secondBase.above()) instanceof SteamerBlockEntity, "Second native replacement steamer missing");
        var second = (SteamerBlockEntity) level.getBlockEntity(secondBase.above());
        int secondFood = foodSlots(second);
        check(second.getBlockState().getValue(SteamerBlock.HALF) && secondFood == (repaired ? 4 : 0), "Second placement differs from exact repaired/original custody expectation");
        check(foodInInventory() == 4 && emptyContainers() == 1, "Lifecycle changed served food or retrieved empty container");
        report.addProperty("servedCookedFood", 4); report.addProperty("firstPlacedFood", 4); report.addProperty("secondPlacedFood", secondFood);
        report.addProperty("nativeDropEntitiesRetired", drops.stream().allMatch(Entity::isRemoved));
        report.addProperty("status", repaired ? "CONSERVED_ALL12_COOKED_FOOD" : "ORIGINAL_REMAINING_DATA_LOSS4_REPRODUCED");
        report.addProperty("scope", "Actual game-mode Use/lid/empty-tier retirement and survival destroyBlock, real native drop entities and ordinary item-entity ticks, explicit original playerTouch pickup callback, native inventory merge, original held instance and two native placements. Constructed level player/mock channel; no physical mining/input, automatic player collision, TCP, disk reopen, cancellation or full-cohort claim.");
        return true;
    }

    void close() {
        int discarded = 0; for (var drop : drops) if (!drop.isRemoved()) { drop.discard(); discarded++; }
        report.addProperty("ownedCleanupDiscardedDrops", discarded); report.addProperty("ownedDropEntitiesRetired", drops.stream().allMatch(Entity::isRemoved));
    }
    private void selectEmptyHand() {
        for (int slot = 0; slot < 8; slot++) if (player.getInventory().getItem(slot).isEmpty()) { player.getInventory().selected = slot; return; }
        throw new AssertionError("No empty native hotbar slot for controlled lifecycle action");
    }
    private void use(BlockPos pos, String name) {
        player.setPos(Vec3.atCenterOf(pos.north()).add(0, 1, 0));
        var result = player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        var row = new JsonObject(); row.addProperty("action", name); row.addProperty("result", result.toString()); row.addProperty("hand", player.getMainHandItem().saveOptional(level.registryAccess()).toString()); actions.add(row);
        check(result.consumesAction(), "Native lifecycle Use refused: " + name);
    }
    private int foodSlots(SteamerBlockEntity entity) {
        int count = 0;
        for (var stack : entity.getItems()) if (!stack.isEmpty()) { check(ItemStack.isSameItemSameComponents(stack, food), "Native lifecycle introduced unexpected food components"); count += stack.getCount(); }
        return count;
    }
    private int foodInInventory() { return player.getInventory().items.stream().filter(s -> ItemStack.isSameItemSameComponents(s, food)).mapToInt(ItemStack::getCount).sum(); }
    private int emptyContainers() { return player.getInventory().items.stream().filter(s -> s.is(portable == null ? lower.getBlockState().getBlock().asItem() : portable.getItem()) && !s.has(DataComponents.BLOCK_ENTITY_DATA)).mapToInt(ItemStack::getCount).sum(); }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
