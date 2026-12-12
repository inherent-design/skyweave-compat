package design.inherent.skyweavecompat.fishing;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;
import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Queries only the sender's own saved snapshot. No client supplied identity, catch, reward, or write route. */
public final class FishCollectionNetwork {
    public static BiConsumer<FishCollectionPacket, Connection> client = (packet, connection) -> {};
    public static BiConsumer<FishCatchNotice, Connection> catchClient = (packet, connection) -> {};
    private static final Map<ServerPlayer, Long> LAST = new WeakHashMap<>();
    private FishCollectionNetwork() {}
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("fish-catch-2").optional().playToClient(FishCatchNotice.TYPE, FishCatchNotice.CODEC,
                (packet, context) -> catchClient.accept(packet, context.connection()));
        event.registrar("fish-collection-1").optional().playBidirectional(FishCollectionPacket.TYPE, FishCollectionPacket.CODEC,
                (packet, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        if (packet.page() != null) return;
                        long now = player.serverLevel().getGameTime();
                        var last = LAST.get(player);
                        if (last != null && now >= last && now - last < 5) return;
                        LAST.put(player, now);
                        PacketDistributor.sendToPlayer(player, new FishCollectionPacket(packet.offset(), FishRecords.page(player, packet.offset())));
                    } else if (packet.page() != null) client.accept(packet, context.connection());
                });
    }

}
