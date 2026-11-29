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
public final class CanopyModuleRecipe extends CustomRecipe {
    private final boolean dismantle;
    public CanopyModuleRecipe(CraftingBookCategory category, boolean dismantle) { super(category); this.dismantle = dismantle; }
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
