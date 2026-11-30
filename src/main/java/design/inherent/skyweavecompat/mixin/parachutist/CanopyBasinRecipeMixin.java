/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import design.inherent.skyweavecompat.parachutist.CanopyModuleRecipe;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/** The native basin owns debit/output simulation; our dynamic recipe owns its component-bearing result. */
@Pseudo
@Mixin(targets = "com.simibubi.create.content.processing.basin.BasinRecipe", remap = false)
public abstract class CanopyBasinRecipeMixin {
    @WrapOperation(method = "apply(Lcom/simibubi/create/content/processing/basin/BasinBlockEntity;Lnet/minecraft/world/item/crafting/Recipe;Z)Z",
            at = @At(value = "INVOKE", target = "Lcom/simibubi/create/foundation/recipe/DummyCraftingContainer;asCraftInput()Lnet/minecraft/world/item/crafting/CraftingInput;"))
    private static CraftingInput skyweave$consumedInput(@Coerce Object container, Operation<CraftingInput> original,
            @Share("skyweave$canopyInput") LocalRef<CraftingInput> input) {
        // Create's dummy overrides indexed access but inherits an empty 0x0 backing grid.
        // The first native pass is simulation; retain its pre-debit components for the commit pass.
        if (input.get() == null) {
            var source = (net.minecraft.world.Container) container;
            var items = new java.util.ArrayList<ItemStack>();
            for (int i = 0; i < source.getContainerSize(); i++) items.add(source.getItem(i).copy());
            input.set(CraftingInput.of(items.size(), 1, items));
        }
        return original.call(container);
    }

    @WrapOperation(method = "apply(Lcom/simibubi/create/content/processing/basin/BasinBlockEntity;Lnet/minecraft/world/item/crafting/Recipe;Z)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/crafting/Recipe;getResultItem(Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack skyweave$canopyResult(Recipe<?> recipe, HolderLookup.Provider registries,
            Operation<ItemStack> original, @Share("skyweave$canopyInput") LocalRef<CraftingInput> input) {
        return recipe instanceof CanopyModuleRecipe canopy && canopy.getIngredients().size() == 2
                ? canopy.assemble(java.util.Objects.requireNonNull(input.get(), "Missing native basin crafting input"), registries)
                : original.call(recipe, registries);
    }
}
