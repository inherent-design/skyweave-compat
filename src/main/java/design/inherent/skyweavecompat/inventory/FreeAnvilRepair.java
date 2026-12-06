package design.inherent.skyweavecompat.inventory;

import net.minecraft.world.item.ItemStack;

/** The native recipe has already validated its inputs and produced this candidate. */
public final class FreeAnvilRepair {
    private FreeAnvilRepair() {}
    public static boolean improvesDurability(ItemStack input, ItemStack donor, ItemStack output) {
        return !input.isEmpty() && !donor.isEmpty() && !output.isEmpty()
                && input.isDamageableItem() && output.is(input.getItem())
                && output.getDamageValue() < input.getDamageValue();
    }
}
