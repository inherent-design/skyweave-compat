/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.parachutist.backpack;

import com.tiviacz.travelersbackpack.capability.AttachmentUtils;
import design.inherent.skyweavecompat.parachutist.CanopyModule;
import design.inherent.skyweavecompat.parachutist.CanopySources;
import net.minecraft.world.entity.player.Player;

/** Native worn-backpack authority, including the provider's selected attachment integration. */
public final class BackpackCanopies {
    private BackpackCanopies() {}
    public static CanopySources.Binding choose(Player player) {
        var host = AttachmentUtils.getWearingBackpack(player); if (host.isEmpty()) return null;
        var wrapper = AttachmentUtils.getBackpackWrapper(player, host, AttachmentUtils.UPGRADES_ONLY.get());
        var slots = wrapper.getUpgrades();
        // A native upgrade is unique by class; lowest actual slot provides deterministic recovery for malformed saves.
        for (int i = 0; i < slots.getSlots(); i++) {
            var module = slots.getStackInSlot(i); var canopy = CanopyModule.canopy(module);
            if (!canopy.isEmpty() && wrapper.getUpgrade(CanopyUpgrade.class).isPresent())
                return new CanopySources.Binding(true, host, i, module.copy(), canopy);
        }
        return null;
    }
    public static boolean valid(Player player, CanopySources.Binding binding) {
        var host = AttachmentUtils.getWearingBackpack(player);
        if (host.isEmpty() || host != binding.host()) return false;
        var wrapper = AttachmentUtils.getBackpackWrapper(player, host, AttachmentUtils.UPGRADES_ONLY.get());
        var slots = wrapper.getUpgrades();
        return binding.slot() >= 0 && binding.slot() < slots.getSlots()
                && net.minecraft.world.item.ItemStack.matches(binding.module(), slots.getStackInSlot(binding.slot()))
                && wrapper.getUpgrade(CanopyUpgrade.class).isPresent();
    }
}
