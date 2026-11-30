/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.parachutist;

import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

/** Two original components in; the same two components back out, without modifying recipe input. */
public final class CanopyModuleRecipe extends ShapelessRecipe {
    private final boolean dismantle;
    public CanopyModuleRecipe(CraftingBookCategory category, boolean dismantle) {
        super("", category, displayResult(dismantle), displayIngredients(dismantle));
        this.dismantle = dismantle;
    }
    private static ItemStack displayResult(boolean dismantle) {
        var blank = registered("travelersbackpack:blank_upgrade");
        return dismantle ? blank : CanopyModule.create(registered("parachutist:parachute"), blank);
    }
    private static NonNullList<Ingredient> displayIngredients(boolean dismantle) {
        var ingredients = NonNullList.<Ingredient>create();
        var assemblies = new java.util.ArrayList<ItemStack>();
        assemblies.add(registered("parachutist:parachute"));
        for (var color : net.minecraft.world.item.DyeColor.values())
            assemblies.add(registered("parachutist:" + color.getName() + "_parachute"));
        if (dismantle) {
            var blank = registered("travelersbackpack:blank_upgrade");
            ingredients.add(Ingredient.of(assemblies.stream().map(canopy -> CanopyModule.create(canopy, blank))));
        } else {
            ingredients.add(Ingredient.of(assemblies.stream()));
            ingredients.add(Ingredient.of(registered("travelersbackpack:blank_upgrade")));
        }
        return ingredients;
    }
    private static ItemStack registered(String id) {
        return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(id)));
    }
    // Keep the existing special-recipe book policy; viewer discovery uses ShapelessRecipe metadata.
    @Override public boolean isSpecial() { return true; }
    @Override public boolean matches(CraftingInput input, Level level) {
        return OptionalIntegrations.enabled(Feature.PARACHUTIST_BACKPACK) && !assemble(input, level.registryAccess()).isEmpty();
    }
    @Override public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack canopy = ItemStack.EMPTY, blank = ItemStack.EMPTY, module = ItemStack.EMPTY;
        int count = 0;
        for (int i = 0; i < input.size(); i++) {
            var stack = input.getItem(i); if (stack.isEmpty()) continue; count++;
            if (dismantle && stack.is(CanopyModule.item())) module = stack;
            else if (!dismantle && CanopyModule.isAssembly(stack)) canopy = stack;
            else if (!dismantle && CanopyModule.isBlank(stack)) blank = stack;
            else return ItemStack.EMPTY;
        }
        return dismantle ? count == 1 ? CanopyModule.blank(module) : ItemStack.EMPTY
                : count == 2 ? CanopyModule.create(canopy, blank) : ItemStack.EMPTY;
    }
    @Override public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        var remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        if (dismantle) for (int i = 0; i < input.size(); i++) {
            if (!input.getItem(i).isEmpty()) {
                remaining.set(i, CanopyModule.canopy(input.getItem(i))); break;
            }
        }
        return remaining;
    }
    @Override public boolean canCraftInDimensions(int width, int height) { return width * height >= (dismantle ? 1 : 2); }
    @Override public RecipeSerializer<?> getSerializer() { return dismantle ? CanopyModule.DISMANTLE.get() : CanopyModule.COMBINE.get(); }
}
