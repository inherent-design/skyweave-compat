/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.parachutist;

import com.diggydwarff.parachutist.ParachuteState;
import com.diggydwarff.parachutist.WingsuitRig;
import com.diggydwarff.parachutist.WingsuitState;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import java.util.function.BiConsumer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Server choice bound to one actual host until retraction; no physics replacement or auto-failover. */
public final class CanopySources {
    public record Binding(boolean backpack, ItemStack host, int slot, ItemStack module, ItemStack canopy) {}
    public interface Owner {
        ResponsiveDeployment.Request skyweave$deploymentRequest();
        void skyweave$deploymentRequest(ResponsiveDeployment.Request value);
        Binding skyweave$canopyBinding();
        void skyweave$canopyBinding(Binding value);
        ItemStack skyweave$trackedCanopy();
        void skyweave$trackedCanopy(ItemStack value);
    }
    public static BiConsumer<CanopySourcePacket, net.neoforged.neoforge.network.handling.IPayloadContext> client = (packet, context) -> {};
    public static java.util.function.BooleanSupplier clientChannel = () -> false;
    private CanopySources() {}
    public static void register(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("canopy-source-1").optional()
                .playToClient(CanopySourcePacket.TYPE, CanopySourcePacket.CODEC, (packet, context) -> client.accept(packet, context)));
        // Send the selected item before the provider's corresponding tracking-state event.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, (PlayerEvent.StartTracking event) -> {
            if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof ServerPlayer subject)
                send(subject, viewer, ParachuteState.deployed(subject) ? equipped(subject) : ItemStack.EMPTY);
        });
    }
    public static Binding choose(Player player) {
        var suit = WingsuitState.equipped(player); var attached = WingsuitRig.parachute(suit);
        if (!attached.isEmpty()) return new Binding(false, suit, -1, ItemStack.EMPTY, attached);
        if (OptionalIntegrations.enabled(Feature.PARACHUTIST_BACKPACK))
            return design.inherent.skyweavecompat.parachutist.backpack.BackpackCanopies.choose(player);
        return null;
    }
    public static ItemStack equipped(Player player) {
        if (ParachuteState.deployed(player)) {
            if (player.level().isClientSide) return clientChannel.getAsBoolean()
                    ? ((Owner)player).skyweave$trackedCanopy().copy()
                    : WingsuitRig.parachute(WingsuitState.equipped(player));
            var binding = ((Owner)player).skyweave$canopyBinding();
            return valid(player, binding) ? binding.canopy.copy() : ItemStack.EMPTY;
        }
        var candidate = choose(player);
        if (candidate == null || candidate.backpack && (player.level().isClientSide ? !clientChannel.getAsBoolean()
                : !(player instanceof ServerPlayer server) || !channel(server))) return ItemStack.EMPTY;
        return candidate.canopy.copy();
    }
    public static boolean valid(Player player, Binding binding) {
        if (binding == null) return false;
        if (binding.backpack) return OptionalIntegrations.enabled(Feature.PARACHUTIST_BACKPACK)
                && design.inherent.skyweavecompat.parachutist.backpack.BackpackCanopies.valid(player, binding);
        return WingsuitState.equipped(player) == binding.host
                && ItemStack.matches(WingsuitRig.parachute(binding.host), binding.canopy);
    }
    public static boolean begin(ServerPlayer player) {
        var binding = choose(player);
        // A backpack source needs the client adapter; never silently start a server-only canopy.
        if (binding == null || binding.backpack && !channel(player)) return false;
        ((Owner)player).skyweave$canopyBinding(binding);
        broadcast(player, binding.canopy); return true;
    }
    public static void end(ServerPlayer player) {
        ((Owner)player).skyweave$canopyBinding(null); broadcast(player, ItemStack.EMPTY);
    }
    private static void broadcast(ServerPlayer player, ItemStack canopy) {
        send(player, player, canopy);
        for (var viewer : player.serverLevel().getChunkSource().chunkMap.getPlayers(player.chunkPosition(), false))
            if (viewer != player) send(player, viewer, canopy);
    }
    private static void send(ServerPlayer subject, ServerPlayer viewer, ItemStack canopy) {
        if (channel(viewer)) PacketDistributor.sendToPlayer(viewer,
                new CanopySourcePacket(subject.getId(), subject.getUUID(), subject.level().dimension().location(), canopy));
    }
    private static boolean channel(ServerPlayer player) { return player.connection != null && player.connection.getConnection().isConnected() && player.connection.hasChannel(CanopySourcePacket.TYPE); }
}
