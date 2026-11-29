/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonObject;
import com.tiviacz.travelersbackpack.inventory.BackpackWrapper;
import com.tiviacz.travelersbackpack.items.upgrades.UpgradeItem;
import design.inherent.skyweavecompat.parachutist.CanopyModule;
import design.inherent.skyweavecompat.parachutist.backpack.CanopyUpgrade;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;

/** Native manager and original component custody, independently from flight source selection. */
final class CanopyBackpackProbe {
    static JsonObject run(MinecraftServer server) {
        var result = new JsonObject();
        check(CanopyModule.item() instanceof UpgradeItem, "Active item is not a native upgrade");
        var canopy = item("parachutist:blue_parachute");
        canopy.set(DataComponents.CUSTOM_NAME, Component.literal("Exact canopy"));
        var blank = item("travelersbackpack:blank_upgrade");
        blank.set(DataComponents.CUSTOM_NAME, Component.literal("Exact blank"));
        var input = CraftingInput.of(2, 1, List.of(canopy.copy(), blank.copy()));
        var combine = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, server.overworld()).orElseThrow();
        var module = combine.value().assemble(input, server.registryAccess());
        check(ItemStack.matches(canopy, CanopyModule.canopy(module)) && ItemStack.matches(blank, CanopyModule.blank(module)), "Module changed either component");
        check(ItemStack.matches(input.getItem(0), canopy) && ItemStack.matches(input.getItem(1), blank), "Module recipe query mutated input");
        var backpack = item("travelersbackpack:standard");
        var wrapper = BackpackWrapper.fromStack(backpack);
        var slots = wrapper.getUpgrades();
        var manager = wrapper.getUpgradeManager();
        check(slots.getSlots() == 2, "Leather upgrade capacity differs");
        slots.setStackInSlot(0, module.copy());
        check(manager.applyUpgrade(0) && manager.hasUpgradeInSlot(0) && wrapper.getUpgrade(CanopyUpgrade.class).isPresent(), "Native manager did not activate upgrade");
        check(!manager.canAddUpgrade((UpgradeItem)CanopyModule.item()), "Duplicate upgrade would stack");
        var stored = backpack.copy();
        var reopened = BackpackWrapper.fromStack(stored);
        check(ItemStack.matches(reopened.getUpgrades().getStackInSlot(0), module)
                && reopened.getUpgrade(CanopyUpgrade.class).isPresent(), "Native backpack component recovery lost active module");
        var removed = reopened.getUpgrades().extractItem(0, 1, false);
        check(reopened.getUpgradeManager().invalidateUpgrade(0) && ItemStack.matches(removed, module) && reopened.getUpgrade(CanopyUpgrade.class).isEmpty(), "Native removal changed payload or retained upgrade");
        var recoveryInput = CraftingInput.of(1, 1, List.of(removed));
        var recovery = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, recoveryInput, server.overworld()).orElseThrow();
        check(ItemStack.matches(recovery.value().assemble(recoveryInput, server.registryAccess()), blank)
                && ItemStack.matches(recovery.value().getRemainingItems(recoveryInput).get(0), canopy), "Module recovery changed payload or blank");
        check(CanopyModule.canopy(new ItemStack(CanopyModule.item())).isEmpty(), "Uninitialized module became a canopy source");
        check(!slots.isItemValid(1, new ItemStack(Items.STONE)), "Native upgrade slots admitted foreign item");
        result.addProperty("nativeUpgradeManagerInsertionDuplicateRefusalRemoval", true);
        result.addProperty("nativeBackpackComponentRoundtrip", true);
        result.addProperty("losslessModuleRecipes", true);
        result.addProperty("slots", slots.getSlots());
        try { result.add("nativePlayerData", CanopyCustodyProbe.run(server)); }
        catch (Exception failure) { throw new IllegalStateException("Native canopy player-data custody failed", failure); }
        result.addProperty("scope", "Original RecipeManager and explicit UpgradeManager apply/invalidate kernels; no real menu, disk, source bridge, input, flight, or transport claim");
        return result;
    }
    private static ItemStack item(String name) {
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(name));
        check(item != Items.AIR, "Missing original item " + name); return new ItemStack(item);
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
