/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.mehvahdjukaar.amendments.common.recipe.CauldronRecipeUtils;
import net.mehvahdjukaar.moonlight.api.fluids.SoftFluidStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;

/** Actual loaded recipe manager and original cauldron kernel, using disposable scratch stacks only. */
final class CauldronRecipeKernelReview {
    static void capture(ServerPlayer player, JsonObject report) {
        if (player == null || !player.getServer().isSameThread()) throw new IllegalStateException("Recipe kernel requires native server thread and owned actor");
        var version = net.neoforged.fml.ModList.get().getModContainerById("amendments")
                .map(mod -> mod.getModInfo().getVersion().toString()).orElse("absent");
        if (!version.equals("1.21-2.3.6")) throw new IllegalStateException("Unreviewed native cauldron recipe provider");
        report.addProperty("scope", "Original loaded crafting recipe manager and Amendments common recipe kernel; disposable scratch item/fluid stacks only. No player inventory, world, recipe, tag, or configuration writes. Not physical dropped-item/stirring, paid-custody, remote, or complete cauldron-recipe qualification.");
        var level = player.serverLevel();
        var item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("create:wheat_flour")).orElseThrow();
        var flour = new ItemStack(item); flour.set(DataComponents.CUSTOM_NAME, Component.literal("Recipe kernel flour"));
        var inputs = new ArrayList<ItemStack>(List.of(new ItemStack(Items.WATER_BUCKET), flour.copy(), ItemStack.EMPTY, ItemStack.EMPTY));
        var input = CraftingInput.of(2, 2, inputs);
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
        var expected = recipe.value().assemble(input, level.registryAccess());
        var remainders = recipe.value().getRemainingItems(input);
        require(BuiltInRegistries.ITEM.getKey(expected.getItem()).toString().equals("kaleidoscope_cookery:raw_dough") && expected.getCount() == 1,
                "Loaded one-flour native recipe does not match authored Cookery dough bridge");
        require(remainders.stream().filter(s -> !s.isEmpty()).count() == 1
                        && remainders.stream().anyMatch(s -> s.is(Items.BUCKET) && s.getCount() == 1),
                "Ordinary native dough recipe lost its single bucket remainder");
        report.addProperty("ordinaryRecipe", recipe.id().toString()); report.addProperty("ordinaryOutput", expected.save(level.registryAccess()).toString());
        report.addProperty("ordinaryRemainder", "one native empty bucket");
        var mapping = SoftFluidStack.fromItem(new ItemStack(Items.WATER_BUCKET), level.registryAccess());
        require(mapping != null, "Native Moonlight has no water-bucket fluid mapping");
        var water = mapping.getFirst(); int capacity = water.getCount();
        report.addProperty("nativeBucketFluidUnits", capacity);
        report.addProperty("nativeCategoryCapacity", mapping.getSecond().getCapacity());
        int cauldronMax = net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL.getPossibleValues().stream()
                .mapToInt(Integer::intValue).max().orElseThrow();
        report.addProperty("nativeLayeredCauldronMaximum", cauldronMax);
        report.addProperty("unitScope", "Bucket-positive kernels use the actual mapped bucket amount on scratch stacks. This need not fit a placed layered water cauldron; its full native level is tested separately.");
        require(capacity > 0 && capacity <= 64 && mapping.getSecond().getCapacity() == capacity,
                "Native bucket mapping and its own container category disagree");
        var cases = new JsonArray(); report.add("cases", cases);
        for (boolean boiling : List.of(false, true)) {
            var ingredient = flour.copy(); var fluid = water.copy();
            var row = new JsonObject(); cases.add(row); row.addProperty("case", boiling ? "boiling-one-flour" : "cold-one-flour");
            var result = CauldronRecipeUtils.craft(level, boiling, cauldronMax, fluid, new ArrayList<>(List.of(ingredient)));
            row.addProperty("matched", result != null); row.addProperty("ingredientRemaining", ingredient.getCount());
            if (!boiling) {
                require(result == null && ingredient.getCount() == 1 && fluid.getCount() == capacity,
                        "Cold-water native refusal consumed or crafted ordinary flour");
            } else {
                require(result != null, "Boiling-water native kernel did not find loaded dough recipe");
                row.addProperty("result", result.craftedItem().save(level.registryAccess()).toString());
                row.addProperty("fluidRemaining", result.resultFluid().getCount());
                require(ItemStack.matches(result.craftedItem(), expected) && ingredient.isEmpty() && result.resultFluid().isEmpty(),
                        "Native cauldron dough result/count/components or input/fluid cost differs");
                row.addProperty("freeContainerOutput", false);
            }
            row.addProperty("status", "pass");
        }
        for (String kind : List.of("insufficient-water", "not-brewing")) {
            var ingredient = kind.equals("not-brewing") ? new ItemStack(Items.NETHER_WART) : flour.copy();
            var fluid = kind.equals("not-brewing") ? water.copy() : water.copyWithCount(capacity - 1);
            int before = fluid.getCount(); var original = ingredient.copy();
            var row = new JsonObject(); cases.add(row); row.addProperty("case", kind);
            var result = CauldronRecipeUtils.craft(level, true, cauldronMax, fluid, new ArrayList<>(List.of(ingredient)));
            row.addProperty("matched", result != null); row.addProperty("ingredientRemaining", ingredient.getCount());
            require(result == null && ItemStack.matches(ingredient, original) && fluid.getCount() == before,
                    "Native insufficient/unsupported recipe refusal changed scratch custody");
            row.addProperty("status", "pass");
        }
        var full = flour.copy(); var fullRow = new JsonObject(); cases.add(fullRow); fullRow.addProperty("case", "full-layered-water-cauldron");
        var fullResult = CauldronRecipeUtils.craft(level, true, cauldronMax, water.copyWithCount(cauldronMax), new ArrayList<>(List.of(full)));
        fullRow.addProperty("matched", fullResult != null); fullRow.addProperty("ingredientRemaining", full.getCount());
        if (fullResult == null) require(full.getCount() == 1, "Unmatched full cauldron consumed flour");
        else {
            fullRow.addProperty("output", fullResult.craftedItem().save(level.registryAccess()).toString());
            fullRow.addProperty("fluidRemaining", fullResult.resultFluid().getCount());
            require(ItemStack.matches(fullResult.craftedItem(), expected) && full.isEmpty(), "Full cauldron dough differs from ordinary output");
        }
        fullRow.addProperty("interpretation", "Kernel observation at actual layered-water capacity; source caller uses its level as soft-fluid count. Physical heating/stirring still unqualified.");
        var bulk = flour.copyWithCount(8); var row = new JsonObject(); cases.add(row); row.addProperty("case", "bulk-eight-flour-priority");
        var result = CauldronRecipeUtils.craft(level, true, cauldronMax, water.copy(), new ArrayList<>(List.of(bulk)));
        require(result != null, "Native bulk dough kernel did not match");
        row.addProperty("output", result.craftedItem().save(level.registryAccess()).toString()); row.addProperty("ingredientRemaining", bulk.getCount());
        row.addProperty("fluidRemaining", result.resultFluid().getCount());
        require(ItemStack.isSameItemSameComponents(result.craftedItem(), expected)
                        && result.craftedItem().getCount() == 8 - bulk.getCount() && result.resultFluid().isEmpty(),
                "Native bulk result duplicates flour or creates a container");
        row.addProperty("status", "pass");
        row.addProperty("interpretation", "Observe native recipe priority and output per bucket; do not invent equal bulk efficiency with ordinary grid crafting");
        var cakes = new JsonArray(); var signs = new JsonArray();
        for (var block : BuiltInRegistries.BLOCK) {
            if (block instanceof net.minecraft.world.level.block.CakeBlock) cakes.add(BuiltInRegistries.BLOCK.getKey(block).toString());
            if (block instanceof net.minecraft.world.level.block.SignBlock) signs.add(BuiltInRegistries.BLOCK.getKey(block).toString());
        }
        report.add("registeredCakeBlocks", cakes); report.add("registeredSignBlocks", signs);
        report.addProperty("registryScope", "Registration census only; no cake eating, wood-texture render, or placement acceptance");
        report.addProperty("status", "pass_native_recipe_kernel_only");
    }
    private static void require(boolean value, String message) { if (!value) throw new IllegalStateException(message); }
    private CauldronRecipeKernelReview() {}
}
