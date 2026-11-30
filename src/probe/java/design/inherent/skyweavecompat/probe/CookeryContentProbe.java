/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.github.ysbbbbbb.kaleidoscopecookery.block.kitchen.KitchenShelfBlock;
import com.github.ysbbbbbb.kaleidoscopecookery.blockentity.kitchen.KitchenShelfBlockEntity;
import com.github.ysbbbbbb.kaleidoscopecookery.item.RecipeItem;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Native 1.7 content audit, not a replacement inventory or cooking implementation. */
final class CookeryContentProbe {
    private final MinecraftServer server;
    private final ServerLevel level;
    private final FakePlayer player;
    private final JsonObject report = new JsonObject();
    private final List<ItemStack> drops = new ArrayList<>();
    private final Consumer<EntityJoinLevelEvent> dropObserver = this::drop;
    private final Consumer<ServerTickEvent.Post> ticker = ignored -> tick();
    private final BlockPos base = new BlockPos(200, 80, 200);
    private final List<KitchenShelfBlockEntity> connected = new ArrayList<>();
    private final Set<ChunkPos> ownedTickets = new HashSet<>();
    private int phase, started;
    private BarrelBlockEntity barrel;
    private BarrelBlockEntity fullDestinationSource, frontSource, componentSource;
    private KitchenShelfBlockEntity componentShelf;

    private CookeryContentProbe(MinecraftServer server) {
        this.server = server; level = server.overworld(); player = FakePlayerFactory.getMinecraft(level);
    }
    static void start(MinecraftServer server) {
        var probe = new CookeryContentProbe(server);
        NeoForge.EVENT_BUS.addListener(probe.dropObserver);
        try {
            if (System.getProperty("neighbors.probe.cookery").equals("content-reopen")) probe.reopen();
            else probe.setup();
            probe.started = server.getTickCount();
            NeoForge.EVENT_BUS.addListener(probe.ticker);
        } catch (Throwable failure) { probe.finish(failure); }
    }
    private void drop(EntityJoinLevelEvent event) {
        if (event.getLevel() == level && event.getEntity() instanceof ItemEntity item) {
            drops.add(item.getItem().copy()); event.setCanceled(true);
        }
    }
    private void setup() throws Exception {
        report.addProperty("worldGenerator", level.getChunkSource().getGenerator().getClass().getName());
        var counts = new JsonArray(); report.add("shelfCapacity", counts);
        for (int count : new int[]{0, 1, 64, 255, 256, 257, 300}) {
            var shelf = shelf(base.offset(counts.size() * 3, 0, 20), true);
            var handler = shelf.getItemHandler(); var offer = named(Items.WHEAT, count); var before = offer.copy();
            var state = shelf.saveWithoutMetadata(level.registryAccess());
            var simulated = handler.insertItem(0, offer, true);
            check(ItemStack.matches(offer, before) && shelf.getStoredStack().isEmpty()
                    && state.equals(shelf.saveWithoutMetadata(level.registryAccess())), "Shelf simulation mutated state/caller");
            var remainder = handler.insertItem(0, offer, false); int accepted = Math.min(count, 256);
            check(simulated.getCount() == count - accepted && remainder.getCount() == count - accepted
                    && shelf.getStoredStack().getCount() == accepted && ItemStack.matches(offer, before), "Shelf capacity/custody: " + count);
            var saved = shelf.saveWithoutMetadata(level.registryAccess());
            var loaded = new KitchenShelfBlockEntity(shelf.getBlockPos(), shelf.getBlockState()); loaded.setLevel(level);
            loaded.loadWithComponents(saved, level.registryAccess());
            check(ItemStack.matches(shelf.getStoredStack(), loaded.getStoredStack()), "Shelf native NBT lost count/components: " + count);
            var row = new JsonObject(); row.addProperty("offered", count); row.addProperty("stored", accepted);
            row.addProperty("remainder", remainder.getCount()); row.addProperty("nativeNbtRoundtrip", true); counts.add(row);
            var beforeExtract = shelf.saveWithoutMetadata(level.registryAccess());
            var preview = handler.extractItem(0, 300, true);
            check(beforeExtract.equals(shelf.saveWithoutMetadata(level.registryAccess())), "Shelf extraction simulation wrote storage");
            var extracted = handler.extractItem(0, 300, false); int taken = Math.min(accepted, 64);
            check(ItemStack.matches(preview, extracted) && ItemStack.matches(extracted, named(Items.WHEAT, taken))
                    && shelf.getStoredStack().getCount() == accepted - taken, "Native shelf extraction count/components");
            row.addProperty("extracted", taken); row.addProperty("remainingStored", accepted - taken);
        }
        var componentLimited = shelf(base.offset(0, 0, 24), true);
        var limited = named(Items.WHEAT, 256); limited.set(DataComponents.MAX_STACK_SIZE, 4);
        check(componentLimited.getItemHandler().insertItem(0, limited, false).isEmpty(), "Native storage capacity differs for custom stack limit");
        var extractedLimited = componentLimited.getItemHandler().extractItem(0, 256, false);
        check(ItemStack.matches(extractedLimited, limited.copyWithCount(4)) && componentLimited.getStoredStack().getCount() == 252
                && limited.getCount() == 256, "Custom-limit shelf extraction/caller custody");
        report.addProperty("customStackLimitStorageAndExtraction", true);
        var partial = shelf(base.offset(0, 0, 10), true);
        partial.getItemHandler().insertItem(0, named(Items.WHEAT, 7), false);
        for (var rejected : List.of(new ItemStack(Items.STONE, 10), new ItemStack(Items.WHEAT, 10))) {
            var before = partial.saveWithoutMetadata(level.registryAccess()); var original = rejected.copy();
            check(ItemStack.matches(partial.getItemHandler().insertItem(0, rejected, true), original)
                    && ItemStack.matches(partial.getItemHandler().insertItem(0, rejected, false), original)
                    && ItemStack.matches(rejected, original) && before.equals(partial.saveWithoutMetadata(level.registryAccess())), "Shelf mixed components were accepted");
        }
        report.addProperty("shelfMixedTypeAndComponentRefusal", true);
        player.setPos(Vec3.atCenterOf(partial.getBlockPos())); player.setGameMode(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, named(Items.WHEAT, 5)); use(partial, InteractionHand.MAIN_HAND);
        check(player.getMainHandItem().getCount() == 4 && partial.getStoredStack().getCount() == 8, "Normal shelf insertion");
        player.setShiftKeyDown(true); use(partial, InteractionHand.MAIN_HAND); player.setShiftKeyDown(false);
        check(player.getMainHandItem().isEmpty() && partial.getStoredStack().getCount() == 12, "Bulk shelf insertion");
        player.setItemInHand(InteractionHand.OFF_HAND, named(Items.WHEAT, 3)); use(partial, InteractionHand.OFF_HAND);
        check(player.getOffhandItem().getCount() == 3 && partial.getStoredStack().getCount() == 12, "Offhand shelf use changed custody");
        // Native secondary-use bypasses block interaction when either hand holds an item.
        var retainedOffhand = player.getOffhandItem().copy();
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        drops.clear(); use(partial, InteractionHand.MAIN_HAND);
        check(total(Items.WHEAT) == 1 && partial.getStoredStack().getCount() == 11, "Normal shelf retrieval");
        drops.clear(); player.setShiftKeyDown(true); use(partial, InteractionHand.MAIN_HAND); player.setShiftKeyDown(false);
        check(total(Items.WHEAT) == 11 && partial.getStoredStack().isEmpty(), "Bulk shelf retrieval");
        check(retainedOffhand.getCount() == 3, "Offhand control lost its retained offer");
        report.addProperty("nativeGameModeShelfUseAndOffhandRefusal", true); drops.clear();

        for (int i = 0; i < 3; i++) connected.add(shelf(base.east(i), false));
        shelf(base.east(3), true);
        check(KitchenShelfBlock.getConnectedShelves(level, base).size() == 3
                && KitchenShelfBlock.getConnectedShelves(level, base.east(3)).equals(List.of(base.east(3))), "Native shelf connection/isolated placement");
        var flour = item("kaleidoscope_cookery:flour"); var lettuce = item("kaleidoscope_cookery:lettuce");
        set(connected.get(0), named(flour, 5)); set(connected.get(1), named(lettuce, 7));
        var card = new ItemStack(item("kaleidoscope_cookery:recipe_item"));
        RecipeItem.setRecipe(card, RecipeItem.RecipeRecord.stockpot(item("kaleidoscope_cookery:dough_drop_soup"), lettuce, lettuce, lettuce, lettuce, flour, flour));
        var beforeCard = card.copy(); player.setItemInHand(InteractionHand.MAIN_HAND, card); use(connected.get(0), InteractionHand.MAIN_HAND);
        check(ItemStack.matches(player.getMainHandItem(), beforeCard), "Recipe collection consumed/changed the card");
        check(total(flour) == 1 && total(lettuce) == 1 && connected.get(0).getStoredStack().getCount() == 4
                && connected.get(1).getStoredStack().getCount() == 6, "Native card distinct-item collection/custody");
        report.addProperty("recipeCardNativeCollectionDistinctTypes", 2);
        report.addProperty("recipeCardRecordedIngredientUnits", 6);
        report.addProperty("recipeCardQuantityPolicy", "Native collection dispenses one per distinct item type, not the full recipe quantities");
        drops.clear(); foods();
        for (int i = 0; i < connected.size(); i++) set(connected.get(i), named(List.of(Items.WHEAT, Items.CARROT, Items.STONE).get(i), 5));
        drops.clear();
        report.addProperty("blocksTickingBeforeFixtureTicket", level.shouldTickBlocksAt(ChunkPos.asLong(base)));
        ownTicket(); phase = -1;
    }
    private void ownTicket() {
        var chunk = new ChunkPos(base);
        check(!level.getForcedChunks().contains(chunk.toLong()), "Fixture chunk already forced by another owner");
        check(level.setChunkForced(chunk.x, chunk.z, true), "Fixture ticket not acquired"); ownedTickets.add(chunk);
    }
    private void reopen() {
        report.addProperty("worldGenerator", level.getChunkSource().getGenerator().getClass().getName());
        for (int i = 0; i < 3; i++) {
            var loaded = level.getBlockEntity(base.east(i));
            check(loaded instanceof KitchenShelfBlockEntity, "Native saved shelf did not load: " + i);
            connected.add((KitchenShelfBlockEntity) loaded);
        }
        check(ItemStack.matches(connected.get(0).getStoredStack(), named(Items.WHEAT, 19)), "Disk reopened wheat shelf count/components");
        check(ItemStack.matches(connected.get(2).getStoredStack(), named(Items.STONE, 256)), "Disk reopened full shelf count/components");
        barrel = (BarrelBlockEntity) level.getBlockEntity(base.south());
        fullDestinationSource = (BarrelBlockEntity) level.getBlockEntity(base.east(2).south());
        frontSource = (BarrelBlockEntity) level.getBlockEntity(base.north());
        componentSource = (BarrelBlockEntity) level.getBlockEntity(base.west(2).south());
        componentShelf = (KitchenShelfBlockEntity) level.getBlockEntity(base.west(2));
        check(ItemStack.matches(barrel.getItem(0), named(Items.WHEAT, 4))
                && ItemStack.matches(fullDestinationSource.getItem(0), named(Items.STONE, 19)), "Disk reopened native barrel custody");
        check(frontSource.getItem(0).getCount() == 20 && componentSource.getItem(0).getCount() == 20
                && ItemStack.matches(componentShelf.getStoredStack(), new ItemStack(Items.WHEAT, 5)), "Disk reopened refusal fixtures");
        check(level.getBlockState(base.below()).is(Blocks.REDSTONE_BLOCK), "Saved redstone source missing");
        report.addProperty("nativeSavedShelfAndSourceReopened", true); ownTicket(); phase = 4;
    }
    private void tick() {
        try {
            int elapsed = server.getTickCount() - started;
            if (phase == 4) {
                if (!level.shouldTickBlocksAt(ChunkPos.asLong(base))) { check(elapsed < 80, "Reopened shelf chunk never ticking"); return; }
                started = server.getTickCount(); phase = 5;
            } else if (phase == 5 && elapsed >= 84) {
                check(drops.isEmpty(), "Saved steady power produced duplicate drops on reopen");
                check(barrel.getItem(0).isEmpty() && ItemStack.matches(connected.getFirst().getStoredStack(), named(Items.WHEAT, 23)), "Native reopened restock conservation");
                check(fullDestinationSource.getItem(0).getCount() == 19 && connected.get(2).getStoredStack().getCount() == 256
                        && frontSource.getItem(0).getCount() == 20 && componentSource.getItem(0).getCount() == 20, "Reopened full/front/component refusal");
                report.addProperty("nativeReopenedTickerAndSteadyPower", true); finish(null);
            } else if (phase == -1) {
                if (!level.shouldTickBlocksAt(ChunkPos.asLong(base))) { check(elapsed < 80, "Owned shelf chunk never became block-ticking"); return; }
                report.addProperty("blocksTickingBeforeRedstone", true);
                level.setBlockAndUpdate(base.below(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                started = server.getTickCount(); phase = 0;
            } else if (phase == 0 && elapsed >= 4) {
                pulse(4); drops.clear(); level.updateNeighborsAt(base.below(), Blocks.REDSTONE_BLOCK); phase = 1;
            } else if (phase == 1 && elapsed >= 8) {
                check(drops.isEmpty(), "Steady redstone repeated a shelf pulse");
                level.removeBlock(base.below(), false); level.setBlockAndUpdate(base.below(), Blocks.REDSTONE_BLOCK.defaultBlockState()); phase = 2;
            } else if (phase == 2 && elapsed >= 12) {
                pulse(3); drops.clear(); report.addProperty("naturalRedstoneRisingEdgesAndSteadyPower", true);
                barrel = barrel(base.south(), named(Items.WHEAT, 20));
                set(connected.get(2), named(Items.STONE, 255));
                fullDestinationSource = barrel(base.east(2).south(), named(Items.STONE, 20));
                frontSource = barrel(base.north(), named(Items.WHEAT, 20));
                componentShelf = shelf(base.west(2), true); set(componentShelf, new ItemStack(Items.WHEAT, 5));
                componentSource = barrel(base.west(2).south(), named(Items.WHEAT, 20)); phase = 3;
            } else if (phase == 3 && elapsed >= 95) {
                var row = new JsonObject(); row.addProperty("sourceRemaining", barrel.getItem(0).getCount());
                row.addProperty("stored", connected.getFirst().getStoredStack().getCount());
                row.addProperty("fullDestinationSourceRemaining", fullDestinationSource.getItem(0).getCount());
                row.addProperty("fullDestinationStored", connected.get(2).getStoredStack().getCount());
                row.addProperty("frontSourceRemaining", frontSource.getItem(0).getCount());
                row.addProperty("componentSourceRemaining", componentSource.getItem(0).getCount());
                report.add("naturalRestock", row);
                check(barrel.getItem(0).getCount() == 4 && ItemStack.matches(connected.getFirst().getStoredStack(), named(Items.WHEAT, 19)), "Native 16-item/83-tick shelf restock custody");
                check(fullDestinationSource.getItem(0).getCount() == 19 && ItemStack.matches(connected.get(2).getStoredStack(), named(Items.STONE, 256)), "Full-destination source/debit custody");
                check(frontSource.getItem(0).getCount() == 20 && componentSource.getItem(0).getCount() == 20
                        && ItemStack.matches(componentShelf.getStoredStack(), new ItemStack(Items.WHEAT, 5)), "Front/component-incompatible inventory consumed");
                report.addProperty("naturalTickerRestockFromNativeBarrel", true); finish(null);
            }
        } catch (Throwable failure) { finish(failure); }
    }
    private void pulse(int remaining) {
        var row = new JsonObject(); row.addProperty("expectedRemaining", remaining);
        row.addProperty("wheatDrops", total(Items.WHEAT)); row.addProperty("carrotDrops", total(Items.CARROT)); row.addProperty("stoneDrops", total(Items.STONE));
        row.addProperty("blocksTicking", level.shouldTickBlocksAt(ChunkPos.asLong(base)));
        report.add("lastRedstoneObservation", row);
        check(total(Items.WHEAT) == 1 && total(Items.CARROT) == 1 && total(Items.STONE) == 1, "Connected native redstone pulse counts");
        for (var shelf : connected) check(shelf.getStoredStack().getCount() == remaining, "Native redstone storage debit");
    }
    private void foods() {
        var rows = new JsonArray(); report.add("nativeConsumptionContainers", rows);
        var previous = player.gameMode.getGameModeForPlayer();
        try {
            var foods = new ArrayList<>(List.of("kaleidoscope_cookery:cooked_rice", "kaleidoscope_cookery:egg_fried_rice", "kaleidoscope_cookery:dough_drop_soup"));
            for (String fruit : List.of("apple", "caterpillar", "chorus_fruit", "glow_berry", "sweet_berry")) {
                foods.add("kaleidoscope_cookery:" + fruit + "_skewer");
                foods.add("kaleidoscope_cookery:candied_" + fruit + "_skewer");
            }
            for (String id : foods) {
                Item container = id.endsWith("_skewer") ? Items.STICK : Items.BOWL;
                for (int scenario = 0; scenario < 4; scenario++) {
                    boolean creative = scenario == 3, full = scenario == 2; int count = scenario == 0 || creative ? 1 : 2;
                    player.setGameMode(creative ? GameType.CREATIVE : GameType.SURVIVAL); player.getInventory().clearContent();
                    if (full) for (int i = 0; i < 36; i++) player.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
                    var food = named(item(id), count); var before = food.copy(); player.setItemInHand(InteractionHand.MAIN_HAND, food); player.getFoodData().setFoodLevel(2); drops.clear();
                    var result = food.finishUsingItem(level, player); player.setItemInHand(InteractionHand.MAIN_HAND, result);
                    int containers = total(container);
                    for (int i = 0; i < 36; i++) if (player.getInventory().getItem(i).is(container)) containers += player.getInventory().getItem(i).getCount();
                    int expectedContainers = creative && container == Items.BOWL ? 0 : 1;
                    check(containers == expectedContainers, "Native food container return: " + id + "/" + scenario + " containers=" + containers);
                    if (creative || count == 2) check(ItemStack.matches(player.getMainHandItem(), before.copyWithCount(creative ? count : count - 1)), "Native food stack/component custody: " + id);
                    var row = new JsonObject(); row.addProperty("item", id); row.addProperty("count", count); row.addProperty("creative", creative);
                    row.addProperty("inventoryFull", full);
                    row.addProperty("returnedContainer", BuiltInRegistries.ITEM.getKey(container).toString());
                    row.addProperty("returnedContainers", containers);
                    row.addProperty("containerPolicy", container == Items.STICK
                            ? "Native skewer helper returns one stick even in Creative; food remains unchanged in Creative"
                            : "Native bowl foods suppress container return in Creative");
                    if (container == Items.BOWL) row.addProperty("returnedBowls", containers);
                    rows.add(row);
                }
            }
        } finally { player.setGameMode(previous); player.getInventory().clearContent(); drops.clear(); }
    }
    private KitchenShelfBlockEntity shelf(BlockPos pos, boolean isolated) {
        BlockState state = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("kaleidoscope_cookery:kitchen_shelf")).defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH).setValue(KitchenShelfBlock.SNEAK_PLACED, isolated);
        level.setBlockAndUpdate(pos, state);
        return (KitchenShelfBlockEntity) level.getBlockEntity(pos);
    }
    private BarrelBlockEntity barrel(BlockPos pos, ItemStack stack) {
        level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        var barrel = (BarrelBlockEntity) level.getBlockEntity(pos); barrel.setItem(0, stack); barrel.setChanged(); return barrel;
    }
    private void use(KitchenShelfBlockEntity shelf, InteractionHand hand) {
        var hit = new BlockHitResult(Vec3.atCenterOf(shelf.getBlockPos()), Direction.UP, shelf.getBlockPos(), false);
        player.gameMode.useItemOn(player, level, player.getItemInHand(hand), hand, hit);
    }
    private static void set(KitchenShelfBlockEntity shelf, ItemStack stack) { ((ItemStackHandler) shelf.getItemHandler()).setStackInSlot(0, stack); }
    private static Item item(String id) { var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); check(item != Items.AIR, "Missing native item: " + id); return item; }
    private static ItemStack named(Item item, int count) { var stack = new ItemStack(item, count); if (!stack.isEmpty()) stack.set(DataComponents.CUSTOM_NAME, Component.literal("Kitchen shelf custody")); return stack; }
    private int total(Item item) { return drops.stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum(); }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    private void finish(Throwable failure) {
        NeoForge.EVENT_BUS.unregister(ticker); NeoForge.EVENT_BUS.unregister(dropObserver); player.setShiftKeyDown(false);
        for (var chunk : ownedTickets) level.setChunkForced(chunk.x, chunk.z, false);
        report.addProperty("fixtureTicketsReleased", ownedTickets.stream().noneMatch(chunk -> level.getForcedChunks().contains(chunk.toLong())));
        report.addProperty("passed", failure == null);
        report.addProperty("scope", "Owned flat server, original inventory/game-mode Use/recipe-card/redstone/ticker/food finishers and separately marked native saved-region reopen; captured item-spawn requests. No TCP, published-drop pickup, player-data, moving frame or rendering claim.");
        if (failure != null) { report.addProperty("error", failure.toString()); failure.printStackTrace(); }
        try { Files.writeString(FMLPaths.GAMEDIR.get().resolve("cookery-proof.json"), report.toString()); }
        catch (Exception error) { throw new IllegalStateException(error); }
    }
}
