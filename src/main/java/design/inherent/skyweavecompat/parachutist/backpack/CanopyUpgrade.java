/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.parachutist.backpack;

import com.mojang.datafixers.util.Pair;
import com.tiviacz.travelersbackpack.client.screens.BackpackScreen;
import com.tiviacz.travelersbackpack.client.screens.widgets.WidgetBase;
import com.tiviacz.travelersbackpack.client.screens.widgets.UpgradeWidgetBase;
import com.tiviacz.travelersbackpack.inventory.BackpackWrapper;
import com.tiviacz.travelersbackpack.inventory.UpgradeManager;
import com.tiviacz.travelersbackpack.inventory.menu.BackpackBaseMenu;
import com.tiviacz.travelersbackpack.inventory.upgrades.Point;
import com.tiviacz.travelersbackpack.inventory.upgrades.UpgradeBase;
import java.util.List;
import net.minecraft.world.inventory.Slot;

/** Passive upgrade: one native manager slot, no ticking task, storage, or extra controls. */
public final class CanopyUpgrade extends UpgradeBase<CanopyUpgrade> {
    public CanopyUpgrade(UpgradeManager manager, int slot) { super(manager, slot, new Point(0, 0)); }
    @Override public boolean hasTab() { return false; }
    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    @Override public WidgetBase createWidget(BackpackScreen screen, int x, int y) {
        return new UpgradeWidgetBase<>(screen, this, new Point(screen.getGuiLeft() + x, screen.getGuiTop() + y),
                new Point(0, 0), "tooltip.skyweave_compat.canopy_upgrade");
    }
    @Override public List<Pair<Integer, Integer>> getUpgradeSlotsPosition(int x, int y) { return List.of(); }
    @Override public List<? extends Slot> getUpgradeSlots(BackpackBaseMenu menu, BackpackWrapper wrapper, int x, int y) { return List.of(); }
}
