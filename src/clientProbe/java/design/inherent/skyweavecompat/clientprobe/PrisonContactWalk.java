/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweaveprison.PrisonContent;
import design.inherent.skyweaveprison.PrisonServer;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;

/** Follow the original arrival with ordinary walking. No repositioning,
 * visit grant, retries or second approach to the trigger. */
final class PrisonContactWalk {
    static final BlockPos EXIT = new BlockPos(213, 97, 726);
    static final BlockPos START = EXIT.east(2);
    private enum Leg { START, ENTER, HOLD, LEAVE, CLEAR }
    private Leg leg = Leg.START;
    private final UUID actor;
    private final JsonArray steps = new JsonArray();
    private int since = -1;

    PrisonContactWalk(UUID actor, JsonObject report) {
        this.actor = actor;
        report.addProperty("contactActor", actor.toString());
        report.add("contactSteps", steps);
    }

    private JsonArray position(Player p, int tick) {
        require(p.getUUID().equals(actor) && p.level().dimension().equals(PrisonContent.DIMENSION)
                && p.isAlive() && !p.isPassenger() && !p.isVehicle() && !p.isSprinting()
                && !p.isNoGravity() && !p.getAbilities().flying && !p.noPhysics && p.onGround()
                && p.level().hasChunkAt(EXIT) && p.level().getBlockState(EXIT).is(PrisonContent.EXIT.get()),
                "Expected connected traveler and white exit");
        require(p.getX() >= 213 && p.getX() < 216 && Math.abs(p.getZ()-726.5) < .1
                && Math.abs(p.getY()-97) < .01, "Left the level chamber approach");
        var point = new JsonArray();
        point.add(p.getX());
        point.add(p.getY());
        point.add(p.getZ());
        point.add(tick);
        point.add(p.onGround());
        return point;
    }

    JsonObject observe(ServerPlayer player) {
        var state = PrisonServer.returnStatus(player);
        require(player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL && state != null
                && state.activeTrips() == 0 && !state.pending() && state.search() == null
                && state.requests().isEmpty(), "Unvisited exit started a trip");
        var row = new JsonObject();
        row.add("server", position(player, player.server.getTickCount()));
        row.addProperty("contact", state.contact());
        row.addProperty("outcome", state.outcome());
        row.addProperty("activeTrips", state.activeTrips());
        return row;
    }

    boolean step(Minecraft mc, JsonObject row) {
        var p = mc.player;
        var input = p.input;
        require(steps.size() < 160 && mc.gameMode.getPlayerMode() == GameType.SURVIVAL
                && mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == p
                && !mc.options.autoJump().get() && Math.abs(p.getYRot()-90) < .1
                && Math.abs(p.getXRot()-18) < .1, "Unstable contact walk");
        row.addProperty("leg", leg.name());
        row.addProperty("forward", input.up);
        row.addProperty("backward", input.down);
        row.add("client", position(p, p.tickCount));
        steps.add(row);
        require(input.up == (leg == Leg.ENTER) && input.down == (leg == Leg.LEAVE)
                && !input.left && !input.right && !input.jumping && !input.shiftKeyDown, "Unexpected movement input");
        var server = row.getAsJsonArray("server");
        double x = server.get(0).getAsDouble();
        int tick = server.get(3).getAsInt();
        String contact = row.get("contact").getAsString();
        require(contact.isEmpty() || contact.equals(EXIT.toShortString())
                && row.get("outcome").getAsString().equals("unvisited"), "Wrong personal refusal");
        switch (leg) {
            case START -> {
                require(x == 215.5 && p.getX() == x && contact.isEmpty(), "Expected original arrival");
                leg = Leg.ENTER;
                mc.options.keyUp.setDown(true);
            }
            case ENTER -> {
                if (p.getX() <= 213.8) {
                    mc.options.keyUp.setDown(false);
                    leg = Leg.HOLD;
                }
            }
            case HOLD, CLEAR -> {
                boolean holding = leg == Leg.HOLD;
                boolean at = holding ? x < 214 && p.getX() < 214 && !contact.isEmpty()
                        : x >= 215 && p.getX() >= 215 && contact.isEmpty();
                if (!at) {
                    require(since == -1, "Interrupted contact or release");
                    break;
                }
                if (since == -1) since = tick;
                if (tick - since < (holding ? 18 : 5)) break;
                if (!holding) return true;
                leg = Leg.LEAVE;
                since = -1;
                mc.options.keyDown.setDown(true);
            }
            case LEAVE -> {
                if (p.getX() >= 215.2) {
                    mc.options.keyDown.setDown(false);
                    leg = Leg.CLEAR;
                }
            }
        }
        return false;
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new IllegalStateException(message);
    }
}
