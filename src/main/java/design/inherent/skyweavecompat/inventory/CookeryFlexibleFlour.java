/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.inventory;

import com.github.ysbbbbbb.kaleidoscopecookery.crafting.container.StockpotInput;
import com.github.ysbbbbbb.kaleidoscopecookery.crafting.recipe.FlexStockpotRecipe;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/** Reconciles only the two ordinary wheat flours in the actual loaded flexible soup recipe. */
public final class CookeryFlexibleFlour {
    private static final ResourceLocation RECIPE = ResourceLocation.parse("kaleidoscope_cookery:flex_stockpot/dough_drop_soup");
    private static final ResourceLocation CREATE_FLOUR = ResourceLocation.parse("create:wheat_flour");
    private static final ResourceLocation COOKERY_FLOUR = ResourceLocation.parse("kaleidoscope_cookery:flour");
    private static final ResourceLocation LETTUCE = ResourceLocation.parse("kaleidoscope_cookery:lettuce");

    private CookeryFlexibleFlour() { }

    public static boolean admits(FlexStockpotRecipe recipe, StockpotInput input, Level level) {
        if (recipe == null || input == null || level == null || input.size() > 9
                || !recipe.soupBase().equals(input.getSoupBase())) return false;
        var manager = level.getRecipeManager();
        if (manager == null || manager.byKey(RECIPE).map(holder -> holder.value() != recipe).orElse(true)) return false;
        var create = BuiltInRegistries.ITEM.get(CREATE_FLOUR);
        var cookery = BuiltInRegistries.ITEM.get(COOKERY_FLOUR);
        var lettuce = BuiltInRegistries.ITEM.get(LETTUCE);
        if (create == Items.AIR || cookery == Items.AIR || lettuce == Items.AIR) return false;
        var ingredients = recipe.ingredients().stream().filter(value -> !value.isEmpty()).toList();
        if (ingredients.size() != 2) return false;
        int flour = -1;
        for (int index = 0; index < 2; index++) {
            var ingredient = ingredients.get(index);
            if (ingredient.test(new ItemStack(create)) && ingredient.test(new ItemStack(cookery))) {
                if (flour != -1) return false; // Ambiguous or replaced ingredient groups retain native refusal.
                flour = index;
            }
        }
        if (flour == -1 || !ingredients.get(1 - flour).test(new ItemStack(lettuce))) return false;
        boolean seenCreate = false, seenCookery = false;
        Item other = null;
        for (int slot = 0; slot < input.size(); slot++) {
            var stack = input.getItem(slot);
            if (stack.isEmpty()) continue;
            boolean inFlour = ingredients.get(flour).test(stack), inOther = ingredients.get(1 - flour).test(stack);
            if (inFlour == inOther) return false;
            if (inFlour) {
                if (stack.is(create)) seenCreate = true;
                else if (stack.is(cookery)) seenCookery = true;
                else return false; // No new admission for third-party flour identities.
            } else {
                if (other != null && other != stack.getItem()) return false;
                other = stack.getItem(); // Keep native distinct-item behavior for the other ingredient group.
            }
        }
        return seenCreate && seenCookery && other != null;
    }
}
