package design.inherent.skyweavecompat.recovery;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Publishes restored inventory through its native menu owner, without altering claim or item policy. */
public final class GraveInventorySync {
    private static final ThreadLocal<ServerPlayer> PUBLISHING = new ThreadLocal<>();
    public static Consumer<GraveInventoryNotice> client = ignored -> {};

    private GraveInventorySync() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("grave-inventory-1").optional().playToClient(
                GraveInventoryNotice.TYPE, GraveInventoryNotice.CODEC,
                (notice, context) -> client.accept(notice));
    }

    public static void restored(ServerPlayer player) {
        // FakePlayer and disconnected actors can restore natively without a negotiated channel.
        // NeoForge's channel lookup assumes a channel exists; native isConnected checks it safely.
        if (player.connection == null || !player.connection.getConnection().isConnected()
                || !player.connection.hasChannel(GraveInventoryNotice.TYPE)) return;
        var previous = PUBLISHING.get();
        PUBLISHING.set(player);
        try {
            player.inventoryMenu.broadcastFullState();
        } finally {
            if (previous == null) PUBLISHING.remove();
            else PUBLISHING.set(previous);
        }
    }

    /** Called only at the original connection's send boundary during this publication. */
    public static Packet<?> bundle(Object connection, Packet<?> packet) {
        var player = PUBLISHING.get();
        if (player == null || player.connection != connection
                || !(packet instanceof ClientboundContainerSetContentPacket inventory)
                || inventory.getContainerId() != player.inventoryMenu.containerId) return packet;
        // The native snapshot and its state id remain unchanged. The native client bundle
        // handler applies both on the game thread, before an IPN tick can inspect the result.
        return new ClientboundBundlePacket(List.of(inventory, new ClientboundCustomPayloadPacket(
                new GraveInventoryNotice(player.getUUID(), inventory.getStateId()))));
    }
}
