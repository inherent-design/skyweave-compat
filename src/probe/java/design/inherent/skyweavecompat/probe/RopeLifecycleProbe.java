/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.simibubi.create.content.kinetics.chainConveyor.ServerChainConveyorHandler;
import design.inherent.skyweavecompat.parachutist.RopeFlight;
import dev.simulated_team.simulated.content.blocks.rope.strand.server.RopeAttachment;
import dev.simulated_team.simulated.content.blocks.rope.strand.server.RopeAttachmentPoint;
import dev.simulated_team.simulated.content.blocks.rope.strand.server.ServerRopeStrand;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/** Explicit post-journey adapter kernel, not extra client input or natural movement proof. */
final class RopeLifecycleProbe {
    static JsonArray run(ServerPlayer player, ServerRopeStrand rope) {
        check(player.server.isSameThread(), "Rope lifecycle kernel left owner thread");
        var rows = new JsonArray();
        check(!RopeFlight.blocked(player), "Original native dismount retained rope stow");
        row(rows, "native-stop-retired", player, false);
        var position = player.position();
        var point = rope.getPoints().get(rope.getPoints().size()/2);
        player.absMoveTo(point.x, point.y, point.z, player.getYRot(), player.getXRot());
        ServerChainConveyorHandler.handleTTLPacket(player);
        row(rows, "generic-ttl-is-not-rope-authority", player, false);
        RopeFlight.received(player, UUID.randomUUID(), false);
        row(rows, "unknown-rope-refused", player, false);
        player.absMoveTo(point.x+128, point.y, point.z, player.getYRot(), player.getXRot());
        request(player, rope);
        row(rows, "real-distant-rope-remains-pending", player, false);
        player.absMoveTo(point.x, point.y, point.z, player.getYRot(), player.getXRot());
        row(rows, "pending-real-rope-activates-near-native-points", player, true);
        check(!com.diggydwarff.parachutist.WingsuitState.canFly(player), "Stow did not reach original eligibility");
        for (var endpoint : new RopeAttachmentPoint[]{RopeAttachmentPoint.START, RopeAttachmentPoint.END}) {
            var original = rope.getAttachment(endpoint);
            var replacement = new RopeAttachment(original.point(), original.subLevelID(), original.blockAttachment());
            check(original != replacement && original.equals(replacement), "Endpoint identity negative lacks equal value");
            rope.addAttachment(player.serverLevel(), endpoint, replacement);
            row(rows, endpoint+"-equal-value-new-owner-record-retires", player, false);
            rope.addAttachment(player.serverLevel(), endpoint, original);
            request(player, rope);
            row(rows, endpoint+"-fresh-native-request-requalifies", player, true);
        }
        RopeFlight.received(player, rope.getUUID(), true);
        row(rows, "explicit-stop-retires", player, false);
        request(player, rope);
        row(rows, "fresh-request-after-stop", player, true);
        for (int tick=0; tick<19; tick++) ServerChainConveyorHandler.tick();
        row(rows, "native-lifetime-last-live-tick", player, true);
        // Another generic producer refreshes its native TTL. It cannot refresh
        // this adapter's independently captured exact-rope request lifetime.
        ServerChainConveyorHandler.handleTTLPacket(player);
        RopeFlight.received(player, UUID.randomUUID(), false);
        ServerChainConveyorHandler.tick();
        check(ServerChainConveyorHandler.hangingPlayers.getInt(player.getUUID())>0, "Generic TTL negative was not live");
        row(rows, "unrelated-ttl-cannot-extend-owned-request", player, false);
        request(player, rope);
        row(rows, "fresh-request-after-expiry", player, true);
        ServerChainConveyorHandler.handleStopRidingPacket(player);
        row(rows, "native-generic-stop-retires", player, false);
        request(player, rope);
        row(rows, "fresh-request-before-correction", player, true);
        player.connection.teleport(position.x, position.y, position.z, player.getYRot(), player.getXRot());
        row(rows, "original-native-teleport-retires", player, false);
        return rows;
    }

    private static void request(ServerPlayer player, ServerRopeStrand rope) {
        ServerChainConveyorHandler.handleTTLPacket(player);
        RopeFlight.received(player, rope.getUUID(), false);
    }

    private static void row(JsonArray rows, String name, ServerPlayer player, boolean expected) {
        boolean actual=RopeFlight.blocked(player);
        check(actual==expected, name+": blocked="+actual);
        var row=new JsonObject(); row.addProperty("case",name);row.addProperty("blocked",actual);
        row.addProperty("nativeTick",ServerChainConveyorHandler.ticks);
        row.addProperty("nativeTtl",ServerChainConveyorHandler.hangingPlayers.getInt(player.getUUID()));
        row.addProperty("ownerStatePresent",((RopeFlight.Owner)player).skyweave$ropeFlight()!=null);
        rows.add(row);
    }

    private static void check(boolean value,String message) { if(!value)throw new AssertionError(message); }
}
