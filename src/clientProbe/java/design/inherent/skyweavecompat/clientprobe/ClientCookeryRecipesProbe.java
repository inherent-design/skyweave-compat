/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.github.ysbbbbbb.kaleidoscopecookery.crafting.container.StockpotInput;
import com.github.ysbbbbbb.kaleidoscopecookery.crafting.recipe.FlexStockpotRecipe;
import com.github.ysbbbbbb.kaleidoscopecookery.init.ModRecipes;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/** Reads actual synchronized client recipes; never replaces recipes, stacks, or cooking. */
final class ClientCookeryRecipesProbe {
    private static FlexStockpotRecipe captured;
    private static Level capturedLevel;
    private ClientCookeryRecipesProbe() { }

    static JsonObject observe(Minecraft mc, String mode, String stage) {
        check(mc.level != null && mc.player != null && mc.getConnection() != null && mc.getSingleplayerServer() != null
                && Files.isRegularFile(mc.gameDirectory.toPath().resolve("misc-review-fixture.json")), "Owned integrated Cookery client required");
        check(List.of("original", "repaired").contains(mode), "Explicit native client expectation required");
        check(List.of("capture", "after-reload").contains(stage), "Explicit client recipe lifecycle stage required");
        var manager = mc.getConnection().getRecipeManager();
        check(mc.level.getRecipeManager() == manager, "Client level and connection use different recipe managers");
        var holder = manager.byKey(ResourceLocation.parse("kaleidoscope_cookery:flex_stockpot/dough_drop_soup")).orElseThrow();
        check(holder.value() instanceof FlexStockpotRecipe, "Synchronized flexible soup recipe missing");
        var recipe = (FlexStockpotRecipe) holder.value();
        var lettuce = item("kaleidoscope_cookery:lettuce"); var create = item("create:wheat_flour"); var cookery = item("kaleidoscope_cookery:flour");
        var variants = List.of(List.of(lettuce, create, create), List.of(lettuce, cookery, cookery),
                List.of(lettuce, create, cookery), List.of(create, cookery), List.of(lettuce, create, Items.STONE), List.of(lettuce, create));
        var rows = new JsonArray();
        for (int index = 0; index < variants.size(); index++) {
            var stacks = NonNullList.withSize(9, ItemStack.EMPTY);
            for (int slot = 0; slot < variants.get(index).size(); slot++) stacks.set(slot, named(variants.get(index).get(slot)));
            var before = stacks.stream().map(ItemStack::copy).toList();
            var base = index == 5 ? ResourceLocation.parse("minecraft:lava") : recipe.soupBase();
            var input = new StockpotInput(stacks, base);
            boolean matched = recipe.matches(input, mc.level);
            var selected = manager.getRecipeFor(ModRecipes.FLEX_STOCKPOT_RECIPE, input, mc.level);
            boolean expected = index < 2 || index == 2 && mode.equals("repaired");
            check(matched == expected, "Client flexible soup mismatch in case " + index);
            check(expected ? selected.isPresent() && selected.get().id().equals(holder.id()) : selected.isEmpty(), "Client recipe picker mismatch in case " + index);
            for (int slot = 0; slot < 9; slot++) check(ItemStack.matches(stacks.get(slot), before.get(slot)), "Client recipe query mutated caller stack");
            var row = new JsonObject(); row.addProperty("case", index); row.addProperty("matched", matched); row.addProperty("expected", expected);
            row.addProperty("selected", selected.map(value -> value.id().toString()).orElse("none")); rows.add(row);
        }
        var mixed = NonNullList.withSize(9, ItemStack.EMPTY); mixed.set(0, named(lettuce)); mixed.set(1, named(create)); mixed.set(2, named(cookery));
        var before = mixed.stream().map(ItemStack::copy).toList(); var input = new StockpotInput(mixed, recipe.soupBase());
        check(!recipe.matches(input, null), "Null client level acquired mixed-flour admission");
        var copy = new FlexStockpotRecipe(recipe.ingredients(), recipe.soupBase(), recipe.result().copy(), recipe.time(), recipe.carrier(), recipe.visuals());
        check(!copy.matches(input, mc.level), "Unmanaged client recipe copy acquired admission");
        boolean changed = false;
        if (stage.equals("capture")) { captured = recipe; capturedLevel = mc.level; }
        else {
            check(captured != null && capturedLevel == mc.level, "Client lifecycle observation crossed level ownership");
            changed = captured != recipe;
            if (changed) check(!captured.matches(input, mc.level), "Stale client recipe retained mixed-flour admission after replacement");
        }
        for (int slot = 0; slot < 9; slot++) check(ItemStack.matches(mixed.get(slot), before.get(slot)), "Client guard query changed caller stack");
        var report = new JsonObject(); report.addProperty("passed", true); report.addProperty("mode", mode); report.addProperty("stage", stage);
        report.addProperty("clientLevelIdentity", System.identityHashCode(mc.level)); report.addProperty("clientRecipeIdentity", System.identityHashCode(recipe));
        report.addProperty("clientManagerIdentity", System.identityHashCode(manager)); report.add("rows", rows);
        report.addProperty("capturedRecipeReplaced", changed); report.addProperty("missingLevelRefused", true); report.addProperty("unmanagedRecipeRefused", true);
        report.addProperty("scope", "Actual synchronized client recipe matches and picker, named read-only inputs, optional captured recipe replacement on the same client level. No physical pot serving, TCP or rendering acceptance.");
        return report;
    }
    private static Item item(String id) { var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); check(item != Items.AIR, "Native client item missing: " + id); return item; }
    private static ItemStack named(Item item) { var stack = new ItemStack(item); stack.set(DataComponents.CUSTOM_NAME, Component.literal("Native client flour custody")); return stack; }
    private static void check(boolean value, String message) { if (!value) throw new IllegalStateException(message); }
}
