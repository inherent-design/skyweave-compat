/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.parachutist;

import design.inherent.skyweavecompat.SkyweaveCompat;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Stable, provider-free save identity; only the admitted implementation is an active upgrade. */
public final class CanopyModule {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SkyweaveCompat.ID);
    private static final DeferredRegister<RecipeSerializer<?>> RECIPES = DeferredRegister.create(Registries.RECIPE_SERIALIZER, SkyweaveCompat.ID);
    private static Supplier<Item> item;
    public static final Supplier<SimpleCraftingRecipeSerializer<CanopyModuleRecipe>> COMBINE = RECIPES.register("canopy_upgrade",
            () -> new SimpleCraftingRecipeSerializer<>(category -> new CanopyModuleRecipe(category, false)));
    public static final Supplier<SimpleCraftingRecipeSerializer<CanopyModuleRecipe>> DISMANTLE = RECIPES.register("canopy_upgrade_dismantle",
            () -> new SimpleCraftingRecipeSerializer<>(category -> new CanopyModuleRecipe(category, true)));

    private CanopyModule() {}
    public static void register(IEventBus bus, boolean active) {
        item = ITEMS.register("canopy_upgrade", () -> active
                ? design.inherent.skyweavecompat.parachutist.backpack.CanopyUpgradeItem.create()
                : new Item(new Item.Properties().stacksTo(1)));
        ITEMS.register(bus); RECIPES.register(bus);
        if (active) bus.addListener((net.neoforged.neoforge.event.AddPackFindersEvent event) -> event.addPackFinders(
                ResourceLocation.fromNamespaceAndPath(SkyweaveCompat.ID, "packs/canopy_backpack"),
                net.minecraft.server.packs.PackType.SERVER_DATA, net.minecraft.network.chat.Component.literal("Canopy backpack upgrade recipes"),
                net.minecraft.server.packs.repository.PackSource.BUILT_IN, true, net.minecraft.server.packs.repository.Pack.Position.TOP));
    }
    public static Item item() { return item.get(); }
    public static boolean isAssembly(ItemStack stack) {
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!id.getNamespace().equals("parachutist")) return false;
        if (id.getPath().equals("parachute")) return true;
        for (var color : net.minecraft.world.item.DyeColor.values())
            if (id.getPath().equals(color.getName() + "_parachute")) return true;
        return false;
    }
    public static boolean isBlank(ItemStack stack) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem())
                .equals(ResourceLocation.parse("travelersbackpack:blank_upgrade"));
    }
    public static ItemStack create(ItemStack canopy, ItemStack blank) {
        if (!isAssembly(canopy) || !isBlank(blank)) return ItemStack.EMPTY;
        var output = new ItemStack(item());
        output.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(canopy.copyWithCount(1), blank.copyWithCount(1))));
        return output;
    }
    public static ItemStack canopy(ItemStack module) { return contents(module, 0); }
    public static ItemStack blank(ItemStack module) { return contents(module, 1); }
    private static ItemStack contents(ItemStack module, int index) {
        if (!module.is(item()) || module.getCount() != 1) return ItemStack.EMPTY;
        var contents = module.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).stream().toList();
        if (contents.size() != 2 || contents.get(0).getCount() != 1 || contents.get(1).getCount() != 1
                || !isAssembly(contents.get(0)) || !isBlank(contents.get(1))) return ItemStack.EMPTY;
        return contents.get(index).copy();
    }
}
