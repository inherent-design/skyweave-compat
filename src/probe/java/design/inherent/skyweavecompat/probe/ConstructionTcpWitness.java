package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.UUID;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Bounded native decoded dispatcher-entry evidence for the dedicated construction fixture only. */
public final class ConstructionTcpWitness {
    private static UUID actor;
    private static final JsonArray entries = new JsonArray();

    private ConstructionTcpWitness() {}

    static synchronized void bind(UUID expected) {
        if (actor != null && !actor.equals(expected)) throw new IllegalStateException("Construction TCP observer actor changed");
        actor = expected;
    }

    public static synchronized void received(PacketFlow flow, Player player) {
        received("native-mortaar-playToServer-dispatch-before-original-packet-handle", flow, player);
    }

    public static synchronized void received(String site, PacketFlow flow, Player player) {
        if (actor == null || flow != PacketFlow.SERVERBOUND || !(player instanceof ServerPlayer real)
                || player instanceof net.neoforged.neoforge.common.util.FakePlayer
                || !actor.equals(player.getUUID()) || real.getServer() == null || !real.getServer().isDedicatedServer()) return;
        if (entries.size() >= 16) throw new IllegalStateException("Construction TCP handler observation budget exceeded");
        var row = new JsonObject(); row.addProperty("observationSite", site); row.addProperty("actor", actor.toString()); row.addProperty("flow", flow.toString());
        row.addProperty("thread", Thread.currentThread().getName()); row.addProperty("serverGameTime", real.serverLevel().getGameTime());
        row.addProperty("playerClass", player.getClass().getName()); entries.add(row);
    }

    static synchronized JsonArray snapshot() { return entries.deepCopy(); }
}
