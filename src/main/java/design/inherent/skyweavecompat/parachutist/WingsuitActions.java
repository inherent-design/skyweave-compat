/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.parachutist;

import com.diggydwarff.parachutist.ParachuteState;
import com.diggydwarff.parachutist.WingsuitState;
import java.util.function.Predicate;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Effective wing flight owns ordinary Use; canopy mode and native dedicated actions stay separate. */
public final class WingsuitActions {
    /** Installed only with the separately admitted shared-hook integration. Read-only, press-scoped authority. */
    public static Predicate<Player> hookAttempt = player -> false;
    private WingsuitActions() {}
    public static boolean flying(Player player) { return !ParachuteState.deployed(player) && WingsuitState.flying(player); }
    private static boolean deny(Player player) { return flying(player) && !hookAttempt.test(player); }
    public static void register() {
        // Ordinary attempts refuse before item/Curios event owners can perform effects.
        // An actual owned hook press keeps the complete native permission event dispatch.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, (PlayerInteractEvent.RightClickBlock event) -> {
            if (deny(event.getEntity())) { event.setCancellationResult(InteractionResult.FAIL); event.setCanceled(true); }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, (PlayerInteractEvent.RightClickItem event) -> {
            if (deny(event.getEntity())) { event.setCancellationResult(InteractionResult.FAIL); event.setCanceled(true); }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, (PlayerInteractEvent.EntityInteract event) -> {
            if (deny(event.getEntity())) { event.setCancellationResult(InteractionResult.FAIL); event.setCanceled(true); }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, (PlayerInteractEvent.EntityInteractSpecific event) -> {
            if (deny(event.getEntity())) { event.setCancellationResult(InteractionResult.FAIL); event.setCanceled(true); }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, (LivingEntityUseItemEvent.Start event) -> {
            if (event.getEntity() instanceof Player player && flying(player)) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, (LivingEntityUseItemEvent.Stop event) -> {
            // A release packet can arrive after wing entry but before the next player tick.
            // Keep native cleanup, without firing a charged item such as a bow.
            if (event.getEntity() instanceof Player player && flying(player)) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (PlayerTickEvent.Pre event) -> {
            var player = event.getEntity();
            // End a use begun before flight before native countdown/finish effects.
            // stopUsingItem retains native cleanup; releaseUsingItem could fire a bow.
            if (player.isUsingItem() && flying(player)) player.stopUsingItem();
        });
    }
    /** Called after every original event listener, before native block/item/entity effects. */
    public static InteractionResult result(Player player, InteractionResult original) {
        if (original != null || !flying(player)) return original;
        return hookAttempt.test(player) ? InteractionResult.PASS : InteractionResult.FAIL;
    }
    public static PlayerInteractEvent.RightClickBlock block(PlayerInteractEvent.RightClickBlock event) {
        if (!flying(event.getEntity()) || event.isCanceled()) return event;
        boolean admitted = hookAttempt.test(event.getEntity()) && event.getUseBlock() != TriState.FALSE && event.getUseItem() != TriState.FALSE;
        // Permission listeners have already run. Do not execute an ordinary block action
        // during a hook-only press; foreign cancellation/consumption/denial remains authoritative.
        event.setCancellationResult(admitted ? InteractionResult.PASS : InteractionResult.FAIL);
        event.setCanceled(true);
        return event;
    }
}
