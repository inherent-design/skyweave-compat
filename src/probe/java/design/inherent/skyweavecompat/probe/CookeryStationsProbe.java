/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.github.ysbbbbbb.kaleidoscopecookery.blockentity.kitchen.StockpotBlockEntity;
import com.github.ysbbbbbb.kaleidoscopecookery.crafting.container.StockpotInput;
import com.github.ysbbbbbb.kaleidoscopecookery.crafting.recipe.FlexStockpotRecipe;
import com.github.ysbbbbbb.kaleidoscopecookery.crafting.recipe.StockpotRecipe;
import com.github.ysbbbbbb.kaleidoscopecookery.init.ModRecipes;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Original placed stockpots, native game-mode Use and normal server ticks; no cooking replacement. */
final class CookeryStationsProbe {
    private record Case(RecipeHolder<StockpotRecipe> recipe, StockpotBlockEntity pot) { }
    private final MinecraftServer server;
    private final ServerLevel level;
    private final FakePlayer player;
    private final GameType previousMode;
    private final JsonObject report = new JsonObject();
    private final List<Case> cases = new ArrayList<>();
    private final Set<ChunkPos> tickets = new HashSet<>();
    private final Consumer<ServerTickEvent.Post> ticker = this::tick;
    private StockpotBlockEntity cold;
    private int started, deadlineTicks;
    private boolean finished;

    private CookeryStationsProbe(MinecraftServer server) {
        this.server = server; level = server.overworld(); player = FakePlayerFactory.getMinecraft(level);
        previousMode = player.gameMode.getGameModeForPlayer();
    }

    static void start(MinecraftServer server) {
        var probe = new CookeryStationsProbe(server);
        try {
            probe.setup(); probe.started = server.getTickCount();
            NeoForge.EVENT_BUS.addListener(probe.ticker);
        } catch (Throwable failure) { probe.finish(failure); }
    }

    static void inspectFlex(MinecraftServer server, JsonObject graph, String mode) {
        check(List.of("original", "repaired").contains(mode), "Explicit flexible-recipe expectation required");
        var holder = server.getRecipeManager().byKey(ResourceLocation.parse("kaleidoscope_cookery:flex_stockpot/dough_drop_soup")).orElseThrow();
        check(holder.value() instanceof FlexStockpotRecipe, "Actual flexible dough-drop recipe missing");
        var recipe = (FlexStockpotRecipe) holder.value();
        var rows = new JsonArray(); var result = new JsonObject(); result.add("rows", rows); graph.add("cookeryFlex", result);
        var lettuce = item("kaleidoscope_cookery:lettuce"); var create = item("create:wheat_flour"); var cookery = item("kaleidoscope_cookery:flour");
        var variants = List.of(List.of(lettuce, create, create), List.of(lettuce, cookery, cookery),
                List.of(lettuce, create, cookery), List.of(create, cookery), List.of(lettuce, create, Items.STONE), List.of(lettuce, create));
        for (int index = 0; index < variants.size(); index++) {
            var items = NonNullList.withSize(9, ItemStack.EMPTY);
            for (int slot = 0; slot < variants.get(index).size(); slot++) items.set(slot, named(variants.get(index).get(slot), 1));
            var before = items.stream().map(ItemStack::copy).toList();
            var base = index == 5 ? ResourceLocation.parse("minecraft:lava") : recipe.soupBase();
            var input = new StockpotInput(items, base);
            boolean matched = recipe.matches(input, server.overworld());
            var selected = server.getRecipeManager().getRecipeFor(ModRecipes.FLEX_STOCKPOT_RECIPE, input, server.overworld());
            boolean expected = index < 2 || index == 2 && mode.equals("repaired");
            var row = new JsonObject(); row.addProperty("case", index); row.addProperty("matched", matched);
            row.addProperty("expected", expected); row.addProperty("soupBase", base.toString());
            row.addProperty("selected", selected.map(value -> value.id().toString()).orElse("none"));
            var ids = new JsonArray(); variants.get(index).forEach(value -> ids.add(BuiltInRegistries.ITEM.getKey(value).toString())); row.add("items", ids); rows.add(row);
            check(matched == expected, "Flexible soup admission differs in case " + index + ": " + matched);
            if (expected) check(selected.isPresent() && selected.get().id().equals(holder.id()), "Native flexible picker selected another recipe");
            for (int slot = 0; slot < 9; slot++) check(ItemStack.matches(items.get(slot), before.get(slot)), "Recipe query mutated caller ingredients");
        }
        result.addProperty("mode", mode); result.addProperty("mixedOrdinaryFlourGapObserved", mode.equals("original"));
        result.addProperty("scope", "Actual loaded flexible Recipe.matches and RecipeManager selection, named input read-only. Original mixed-flour negative is a compatibility gap, not repaired cooking/quality or whole migration acceptance.");
    }

    private void setup() {
        player.setGameMode(GameType.SURVIVAL);
        var recipes = server.getRecipeManager().getAllRecipesFor(ModRecipes.STOCKPOT_RECIPE).stream()
                .filter(holder -> holder.value().syrup()).sorted(java.util.Comparator.comparing(holder -> holder.id().toString())).toList();
        check(recipes.size() == 45, "Expected all 45 native syrup recipes");
        check(recipes.stream().map(holder -> holder.value().carrier().getItems()[0].getItem()).distinct().count() == 5,
                "Expected five native syrup carriers");
        for (var holder : recipes) prepare(holder);
        var soup = server.getRecipeManager().byKey(ResourceLocation.parse("kaleidoscope_cookery:stockpot/dough_drop_soup")).orElseThrow();
        check(soup.value() instanceof StockpotRecipe, "Native dough-drop stockpot recipe missing");
        prepare(new RecipeHolder<>(soup.id(), (StockpotRecipe) soup.value()));
        cold = create(cases.size(), false);
        clear(); use(cold, new ItemStack(Items.WATER_BUCKET)); use(cold, named(Items.SUGAR, 2));
        use(cold, named(item("kaleidoscope_cookery:stockpot_lid"), 1));
        check(cold.getStatus() == 1 && !cold.hasHeatSource(level), "Cold stockpot was not prepared");
        report.addProperty("placedStockpots", cases.size() + 1);
        report.addProperty("syrupRecipes", recipes.size());
        report.addProperty("worldGenerator", level.getChunkSource().getGenerator().getClass().getName());
    }

    private void prepare(RecipeHolder<StockpotRecipe> holder) {
        var recipe = holder.value(); var pot = create(cases.size(), true); clear();
        use(pot, new ItemStack(Items.WATER_BUCKET));
        check(pot.getStatus() == 1 && recipe.soupBase().equals(pot.getSoupBaseId()) && count(Items.BUCKET) == 1,
                "Native water-base container custody: " + holder.id());
        var ingredients = recipe.ingredients().stream().filter(ingredient -> !ingredient.isEmpty()).toList();
        int expected = recipe.syrup() ? Integer.parseInt(holder.id().getPath().substring(holder.id().getPath().lastIndexOf('_') + 1)) : 6;
        check(ingredients.size() == expected, "Declared stockpot ingredient count changed: " + holder.id());
        for (var ingredient : ingredients) {
            check(ingredient.getItems().length > 0, "Unresolved stockpot ingredient: " + holder.id());
            var offered = named(ingredient.getItems()[0].getItem(), 2); var before = offered.copy();
            use(pot, offered);
            check(ItemStack.matches(player.getMainHandItem(), before.copyWithCount(1)), "Ingredient debit/components: " + holder.id());
        }
        check(pot.getInputs().stream().filter(stack -> !stack.isEmpty()).count() == expected,
                "Wrong native ingredient count: " + holder.id());
        if (expected == 9) {
            var before = pot.saveWithoutMetadata(level.registryAccess()); var extra = named(Items.SUGAR, 2);
            use(pot, extra); check(before.equals(pot.saveWithoutMetadata(level.registryAccess()))
                    && ItemStack.matches(player.getMainHandItem(), extra), "Full stockpot accepted an extra ingredient");
        }
        var lid = named(item("kaleidoscope_cookery:stockpot_lid"), 1); use(pot, lid);
        check(pot.hasLid() && ItemStack.matches(pot.getLidItem(), lid), "Lid component custody: " + holder.id());
        check(recipe.time() > 0 && recipe.time() <= 1800, "Cooking time exceeds this bounded fixture: " + holder.id());
        deadlineTicks = Math.max(deadlineTicks, recipe.time() + 100);
        cases.add(new Case(holder, pot));
    }

    private StockpotBlockEntity create(int index, boolean heated) {
        var pos = new BlockPos(32 + index % 8 * 3, 100, 32 + index / 8 * 3);
        var chunk = new ChunkPos(pos);
        if (tickets.add(chunk)) level.setChunkForced(chunk.x, chunk.z, true);
        level.setBlockAndUpdate(pos.below(), Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT, heated));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("kaleidoscope_cookery:stockpot"));
        check(block != Blocks.AIR, "Native stockpot block absent");
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        check(level.getBlockEntity(pos) instanceof StockpotBlockEntity, "Native placed stockpot missing");
        return (StockpotBlockEntity) level.getBlockEntity(pos);
    }

    private void tick(ServerTickEvent.Post event) {
        if (finished || event.getServer() != server) return;
        try {
            int elapsed = server.getTickCount() - started;
            check(cold.getStatus() == 1 && cold.getInputs().stream().filter(stack -> !stack.isEmpty()).count() == 1,
                    "Unheated stockpot cooked or changed ingredient count");
            check(elapsed <= deadlineTicks, "Native placed stockpots did not finish within recipe time + 100 ticks");
            if (cases.stream().anyMatch(value -> value.pot().getStatus() != 3)) return;
            var results = new JsonArray(); report.add("serving", results);
            for (var value : cases) serve(value, results);
            report.addProperty("nativeServerTicks", elapsed);
            report.addProperty("unheatedUnchanged", true);
            finish(null);
        } catch (Throwable failure) { finish(failure); }
    }

    private void serve(Case value, JsonArray rows) {
        var pot = value.pot(); var recipe = value.recipe().value(); var id = value.recipe().id();
        int portions = recipe.syrup() ? Integer.parseInt(id.getPath().substring(id.getPath().lastIndexOf('_') + 1)) : Math.min(9, recipe.result().getCount());
        check(pot.getTakeoutCount() == portions && pot.getSyrupUses() == (recipe.syrup() ? portions : 0),
                "Cooked portion accounting: " + id);
        var saved = pot.saveWithoutMetadata(level.registryAccess());
        var loaded = new StockpotBlockEntity(pot.getBlockPos(), pot.getBlockState()); loaded.setLevel(level);
        loaded.loadWithComponents(saved, level.registryAccess());
        check(saved.equals(loaded.saveWithoutMetadata(level.registryAccess())), "Native station NBT changed: " + id);
        var carrier = recipe.carrier().getItems()[0].getItem();
        clear(); var blocked = named(carrier, portions + 1); var before = blocked.copy();
        check(!pot.takeOutProduct(level, player, blocked) && ItemStack.matches(before, blocked)
                && saved.equals(pot.saveWithoutMetadata(level.registryAccess())), "Lid did not block native serving");
        use(pot, ItemStack.EMPTY);
        check(!pot.hasLid() && ItemStack.matches(player.getMainHandItem(), named(item("kaleidoscope_cookery:stockpot_lid"), 1)),
                "Native lid retrieval changed components: " + id);
        var open = pot.saveWithoutMetadata(level.registryAccess()); var wrong = named(Items.STICK, 2);
        use(pot, wrong);
        check(open.equals(pot.saveWithoutMetadata(level.registryAccess())) && ItemStack.matches(player.getMainHandItem(), wrong),
                "Wrong carrier changed stockpot or caller: " + id);
        clear(); player.setItemInHand(InteractionHand.MAIN_HAND, named(carrier, portions + 1));
        var remaining = player.getMainHandItem().copyWithCount(1);
        for (int i = 0; i < portions; i++) {
            click(pot);
            check(player.getMainHandItem().getCount() == portions - i && count(recipe.result().getItem()) == i + 1,
                    "Native serving debit/result: " + id + " portion " + i);
        }
        check(ItemStack.matches(player.getMainHandItem(), remaining), "Serving lost remaining carrier components: " + id);
        check(pot.getStatus() != 3 && pot.getTakeoutCount() == 0 && pot.getSyrupUses() == 0, "Exhausted pot stayed ready: " + id);
        var empty = pot.saveWithoutMetadata(level.registryAccess()); click(pot);
        check(empty.equals(pot.saveWithoutMetadata(level.registryAccess())) && ItemStack.matches(player.getMainHandItem(), remaining)
                && count(recipe.result().getItem()) == portions, "Repeated empty serving duplicated or consumed items: " + id);
        var row = new JsonObject(); row.addProperty("recipe", id.toString()); row.addProperty("syrup", recipe.syrup());
        row.addProperty("portions", portions); row.addProperty("result", BuiltInRegistries.ITEM.getKey(recipe.result().getItem()).toString());
        row.addProperty("namedCarrierRemainderExact", true); row.addProperty("nativeNbtRoundtrip", true); rows.add(row);
    }

    private void clear() { player.getInventory().clearContent(); player.setItemInHand(InteractionHand.OFF_HAND, named(Items.DIAMOND, 7)); }
    private void use(StockpotBlockEntity pot, ItemStack stack) { player.setItemInHand(InteractionHand.MAIN_HAND, stack.copy()); click(pot); }
    private void click(StockpotBlockEntity pot) {
        player.moveTo(pot.getBlockPos().getX() + .5, pot.getBlockPos().getY(), pot.getBlockPos().getZ() - 1);
        var hit = new BlockHitResult(Vec3.atCenterOf(pot.getBlockPos()), Direction.UP, pot.getBlockPos(), false);
        player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
        check(ItemStack.matches(player.getOffhandItem(), named(Items.DIAMOND, 7)), "Unrelated offhand cargo changed");
    }
    private int count(Item item) {
        int count = 0; for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            var stack = player.getInventory().getItem(i); if (stack.is(item)) count += stack.getCount();
        } return count;
    }
    private static Item item(String id) { var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); check(item != Items.AIR, "Missing item: " + id); return item; }
    private static ItemStack named(Item item, int count) { var stack = new ItemStack(item, count); stack.set(DataComponents.CUSTOM_NAME, Component.literal("Native station custody")); return stack; }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }

    private void finish(Throwable failure) {
        if (finished) return; finished = true; NeoForge.EVENT_BUS.unregister(ticker);
        for (var chunk : tickets) level.setChunkForced(chunk.x, chunk.z, false);
        player.setGameMode(previousMode); player.getInventory().clearContent();
        report.addProperty("passed", failure == null);
        report.addProperty("scope", "Placed native stockpots, original GameMode Use and ordinary server ticks; arranged survival FakePlayer, bounded inventory, in-memory native NBT only. No TCP, client render, disk-reopen, moving frame, lunch bag or whole-Cookery acceptance.");
        if (failure != null) { report.addProperty("error", failure.toString()); failure.printStackTrace(); }
        try { Files.writeString(FMLPaths.GAMEDIR.get().resolve("cookery-stations-proof.json"), report.toString()); }
        catch (Exception error) { throw new IllegalStateException(error); }
    }
}
