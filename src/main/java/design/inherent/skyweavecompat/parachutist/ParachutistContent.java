/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.parachutist;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.CreativeModeTab;
import java.util.stream.Stream;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Optional gameplay retirement; the pack separately owns recipe and discovery removal. */
public final class ParachutistContent {
    private static final ResourceLocation RED_BULL = ResourceLocation.parse("parachutist:red_bull");
    private ParachutistContent() {}

    private static boolean retired(ItemStack stack, boolean drink, boolean canopies) {
        if (stack.isEmpty()) return false;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return (drink && RED_BULL.equals(id)) || (canopies && CANOPIES.contains(id));
    }

    private static final java.util.Set<ResourceLocation> CANOPIES = java.util.stream.Stream.concat(
            java.util.stream.Stream.of("parachute"), java.util.Arrays.stream(net.minecraft.world.item.DyeColor.values())
                    .map(color -> color.getName() + "_parachute"))
            .map(name -> ResourceLocation.fromNamespaceAndPath("parachutist", name)).collect(java.util.stream.Collectors.toUnmodifiableSet());

    public static void register(IEventBus modBus, boolean drink, boolean canopies) {
        modBus.addListener((net.neoforged.neoforge.event.AddPackFindersEvent event) ->
                ParachutistPacks.register(event, drink, canopies));
        modBus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            // The exposed sets are read-only in the pinned NeoForge API. Snapshot before mutation.
            var retired = Stream.concat(event.getParentEntries().stream(), event.getSearchEntries().stream())
                    .filter(stack -> retired(stack, drink, canopies)).toList();
            for (var stack : retired) event.remove(stack, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, (PlayerInteractEvent.RightClickItem event) -> {
            if (!retired(event.getItemStack(), drink, canopies)) return;
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        });
        // Also cover native use started directly, without replaying item use or undoing effects later.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, (LivingEntityUseItemEvent.Start event) -> {
            if (retired(event.getItem(), drink, canopies)) event.setCanceled(true);
        });
    }
}
