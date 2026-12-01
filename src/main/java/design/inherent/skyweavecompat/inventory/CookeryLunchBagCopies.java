/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.inventory;

import com.github.ysbbbbbb.kaleidoscopecookery.init.ModDataComponents;
import com.github.ysbbbbbb.kaleidoscopecookery.item.TransmutationLunchBagItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Gives newly constructed native bags their own contents without changing mutation timing. */
public final class CookeryLunchBagCopies {
    private static final String BAG_CLASS = "com.github.ysbbbbbb.kaleidoscopecookery.item.TransmutationLunchBagItem";
    private static final ResourceLocation CONTENTS = ResourceLocation.parse("kaleidoscope_cookery:transmutation_lunch_bag_items");
    private CookeryLunchBagCopies() { }

    public static void detach(ItemStack stack) {
        // Vanilla also constructs unrelated stacks before optional providers initialize.
        if (stack.isEmpty() || !BAG_CLASS.equals(stack.getItem().getClass().getName())) return;
        var registered = BuiltInRegistries.DATA_COMPONENT_TYPE.get(CONTENTS);
        if (registered == null || !stack.has(registered)) return;
        var type = ModDataComponents.TRANSMUTATION_LUNCH_BAG_ITEMS.get();
        var contents = stack.get(type);
        if (contents == null) return;
        var source = contents.items();
        var owned = new ItemStackHandler(source.getSlots());
        for (int slot = 0; slot < source.getSlots(); slot++) owned.setStackInSlot(slot, source.getStackInSlot(slot).copy());
        // Native of() clips to 24 slots; copying must not discard an existing slot.
        stack.set(type, new TransmutationLunchBagItem.ItemContainer(owned));
    }

    public static boolean sameContents(ItemStackHandler left, ItemStackHandler right) {
        if (left == right) return true;
        if (left == null || right == null || left.getSlots() != right.getSlots()) return false;
        for (int slot = 0; slot < left.getSlots(); slot++)
            if (!ItemStack.matches(left.getStackInSlot(slot), right.getStackInSlot(slot))) return false;
        return true;
    }

    public static int contentsHash(ItemStackHandler contents) {
        if (contents == null) return 0;
        int hash = contents.getSlots();
        for (int slot = 0; slot < contents.getSlots(); slot++) {
            var stack = contents.getStackInSlot(slot);
            hash = 31 * hash + (stack.isEmpty() ? 0 : 31 * ItemStack.hashItemAndComponents(stack) + stack.getCount());
        }
        return hash;
    }
}
