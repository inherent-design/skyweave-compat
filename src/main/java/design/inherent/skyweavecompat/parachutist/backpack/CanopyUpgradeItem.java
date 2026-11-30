/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.parachutist.backpack;

import com.tiviacz.travelersbackpack.inventory.UpgradeManager;
import com.tiviacz.travelersbackpack.inventory.upgrades.UpgradeBase;
import com.tiviacz.travelersbackpack.items.upgrades.UpgradeItem;
import design.inherent.skyweavecompat.parachutist.CanopyModule;
import java.util.Optional;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.function.TriFunction;

/** Resolves only after exact optional-provider admission. Native manager owns insertion/removal. */
public final class CanopyUpgradeItem extends UpgradeItem {
    private CanopyUpgradeItem() { super(new Item.Properties().stacksTo(1), "tooltip.skyweave_compat.canopy_upgrade"); }
    public static Item create() { return new CanopyUpgradeItem(); }
    @Override public boolean hasCraftingRemainingItem(ItemStack stack) { return !CanopyModule.canopy(stack).isEmpty(); }
    @Override public ItemStack getCraftingRemainingItem(ItemStack stack) { return CanopyModule.canopy(stack); }
    @Override public boolean hasBlockFunctionality() { return false; }
    @Override public Class<? extends UpgradeBase<?>> getUpgradeClass() { return CanopyUpgrade.class; }
    @Override public TriFunction<UpgradeManager, Integer, ItemStack, Optional<? extends UpgradeBase<?>>> getUpgrade() {
        return (manager, slot, stack) -> CanopyModule.canopy(stack).isEmpty() ? Optional.empty() : Optional.of(new CanopyUpgrade(manager, slot));
    }
}
