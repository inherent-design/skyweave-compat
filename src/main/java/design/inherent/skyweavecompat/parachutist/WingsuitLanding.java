/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.parachutist;

import com.diggydwarff.parachutist.WingsuitState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** A transient server flight episode, consumed by its original native landing operation. */
public final class WingsuitLanding {
    private WingsuitLanding() {}

    public interface Owner {
        Episode skyweave$flightEpisode();
        void skyweave$flightEpisode(Episode episode);
        boolean skyweave$predictingPosition();
        void skyweave$predictingPosition(boolean predicting);
    }

    public static final class Episode {
        private final ItemStack source;
        private final boolean chest;
        private final ServerLevel level;
        private final ServerGamePacketListenerImpl connection;
        private boolean motion, contact, checking, consumed;
        private Episode(ServerPlayer player) {
            source = WingsuitState.equipped(player);
            chest = player.getItemBySlot(EquipmentSlot.CHEST) == source;
            level = player.serverLevel(); connection = player.connection;
        }
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Pre event) -> {
            if (event.getEntity() instanceof ServerPlayer player) observe(player);
        });
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> {
            if (event.getEntity() instanceof ServerPlayer player) observe(player);
        });
        NeoForge.EVENT_BUS.addListener((LivingEvent.LivingJumpEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) retire(player);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, (LivingFallEvent event) -> {
            if (!(event.getEntity() instanceof ServerPlayer player)) return;
            var episode = current(player);
            if (episode != null && episode.checking && !episode.consumed && episode.motion
                    && player.onGround() && player.mainSupportingBlockPos.isPresent()) {
                episode.consumed = true;
                event.setCanceled(true);
            }
        });
    }

    public static void started(ServerPlayer player, boolean accepted) {
        if (!accepted) { observe(player); return; }
        retire(player);
        if (compatible(player) && !player.onGround() && WingsuitState.flying(player))
            ((Owner)player).skyweave$flightEpisode(new Episode(player));
    }

    /** Called only after the provider's original server motion calculation returned. */
    public static void motion(ServerPlayer player) {
        var episode = current(player);
        if (episode != null && !player.onGround() && WingsuitState.flying(player)) episode.motion = true;
    }

    private static void observe(ServerPlayer player) {
        var episode = current(player);
        if (episode == null) return;
        // The packet listener restores its last accepted position after doTick().
        // Contact during that simulation is not an accepted landing or departure.
        // Still validate the episode's source and lifetime above in this scope.
        if (((Owner)player).skyweave$predictingPosition()) return;
        // Keep first contact through the accepted movement packet's later fall check.
        // A subsequent departure cannot inherit a previous landing's protection.
        if (episode.contact && !player.onGround()) retire(player);
        else if (player.onGround() && player.mainSupportingBlockPos.isPresent()) episode.contact = true;
    }

    public static Episode beginLanding(ServerPlayer player, boolean grounded) {
        observe(player);
        var episode = current(player);
        if (episode != null && grounded && episode.motion && !episode.checking) {
            episode.checking = true;
            return episode;
        }
        return null;
    }

    public static void endLanding(ServerPlayer player, boolean grounded, Episode episode) {
        if (episode != null) episode.checking = false;
        // Consume even a harmless landing or one already cancelled by another owner.
        if (grounded) retire(player);
    }

    public static void retire(ServerPlayer player) {
        ((Owner)player).skyweave$flightEpisode(null);
    }

    private static Episode current(ServerPlayer player) {
        var episode = ((Owner)player).skyweave$flightEpisode();
        if (episode != null && (!compatible(player) || episode.level != player.serverLevel()
                || episode.connection != player.connection || episode.source != WingsuitState.equipped(player)
                || episode.chest != (player.getItemBySlot(EquipmentSlot.CHEST) == episode.source))) {
            retire(player); return null;
        }
        return episode;
    }

    private static boolean compatible(ServerPlayer player) {
        return player.server.isSameThread() && player.isAlive() && !player.isRemoved() && !player.isSpectator()
                && !player.getAbilities().flying && !player.isInWaterOrBubble() && !player.isInLava()
                && !player.isPassenger() && !player.onClimbable() && !player.hasEffect(MobEffects.LEVITATION)
                && !(player instanceof RopeMovement rope && rope.skyweave$ropeMovementActive());
    }
}
