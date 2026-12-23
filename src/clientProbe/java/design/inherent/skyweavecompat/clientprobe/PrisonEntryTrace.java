/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweaveprison.PrisonServer;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Record the existing entry ticket from dispatch to retirement. Only the
 * integrated server reads the trip. The client copies completed observations. */
final class PrisonEntryTrace {
    private final JsonArray rows = new JsonArray();
    private UUID actor;

    void start(ServerPlayer player) {
        actor = player.getUUID();
        sample(player);
    }

    void afterTick(ServerTickEvent.Post event) {
        if (actor == null) return;
        var player = event.getServer().getPlayerList().getPlayer(actor);
        if (player == null) {
            actor = null;
            return;
        }
        sample(player);
    }

    private void sample(ServerPlayer player) {
        var trip = PrisonServer.returnStatus(player);
        if (trip == null) {
            actor = null;
            return;
        }
        var row = new JsonObject();
        row.addProperty("ticksLeft", trip.ticksLeft());
        row.addProperty("pending", trip.pending());
        row.addProperty("readiness", trip.readiness());
        row.addProperty("target", trip.destination());
        row.addProperty("feet", player.blockPosition().toShortString());
        row.addProperty("dimension", player.serverLevel().dimension().location().toString());
        synchronized (rows) {
            rows.add(row);
            // Dispatch, at most 100 preparation ticks, then retirement.
            if (!trip.pending() || rows.size() >= 102) actor = null;
        }
    }

    JsonArray snapshot() {
        synchronized (rows) {
            return rows.deepCopy();
        }
    }
}
