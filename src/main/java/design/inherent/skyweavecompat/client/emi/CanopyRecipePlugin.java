/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client.emi;

import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import design.inherent.skyweavecompat.parachutist.CanopyModule;
import design.inherent.skyweavecompat.parachutist.CanopyModuleRecipe;
import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiCraftingRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.ListEmiIngredient;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.CraftingInput;

/** Presentation only: native crafting and its component-custody transaction retain authority. */
@EmiEntrypoint
public final class CanopyRecipePlugin implements EmiPlugin {
    @Override public void register(EmiRegistry registry) {
        if (!OptionalIntegrations.enabled(Feature.PARACHUTIST_RECIPES)) return;
        for (String name : List.of("canopy_upgrade", "canopy_upgrade_dismantle")) {
            var id = ResourceLocation.fromNamespaceAndPath("skyweave_compat", name);
            var holder = registry.getRecipeManager().byKey(id);
            if (holder.isEmpty() || !(holder.get().value() instanceof CanopyModuleRecipe recipe)) continue;
            var inputs = new java.util.ArrayList<EmiIngredient>();
            for (var ingredient : recipe.getIngredients()) {
                var choices = new java.util.ArrayList<EmiIngredient>();
                for (var example : ingredient.getItems()) {
                    var stack = EmiStack.of(example.copy());
                    if (example.is(CanopyModule.item())) {
                        var remaining = recipe.getRemainingItems(CraftingInput.of(1, 1, List.of(example.copy()))).getFirst();
                        stack.setRemainder(EmiStack.of(remaining));
                    }
                    choices.add(stack);
                }
                // The generic factory compresses alternatives by Item and drops distinct module payloads.
                inputs.add(new ListEmiIngredient(List.copyOf(choices), 1));
            }
            var display = new CanopyCraftingRecipe(inputs,
                    EmiStack.of(recipe.getResultItem(net.minecraft.core.RegistryAccess.EMPTY)), id);
            // EMI applies invalidators after registration; preserve our replacement under the same stable ID.
            var jeiWrapper = ResourceLocation.fromNamespaceAndPath("jei", "/" + id.getNamespace() + "/" + id.getPath());
            registry.removeRecipes(existing -> !(existing instanceof CanopyCraftingRecipe)
                    && (id.equals(existing.getId()) || jeiWrapper.equals(existing.getId())));
            registry.addRecipe(display);
        }
    }

    private static final class CanopyCraftingRecipe extends EmiCraftingRecipe {
        private CanopyCraftingRecipe(List<EmiIngredient> inputs, EmiStack output, ResourceLocation id) {
            super(inputs, output, id, true);
        }
        // A representative display is not authority to plan arbitrary named or component-bearing outputs.
        @Override public boolean supportsRecipeTree() { return false; }
    }
}
