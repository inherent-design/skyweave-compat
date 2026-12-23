/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweaveprison.PrisonContent;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.phys.Vec3;

/** Start at the arranged lower view. Only forward and backward keys move the
 * player until both sides have settled on the original gallery again. */
final class PrisonGalleryWalk {
    private enum Leg { START, ASCEND, HIGH, DESCEND, LOW }
    private final JsonObject report = new JsonObject();
    private final JsonArray samples = new JsonArray();
    private final Vec3 origin;
    private final int dx, dz;
    private final UUID actor;
    private final Trace client = new Trace(), server = new Trace();
    private Leg leg = Leg.START;
    private int stable;

    PrisonGalleryWalk(BlockPos low, BlockPos high, UUID actor, JsonObject parent, String key) {
        origin = Vec3.atBottomCenterOf(low);
        dx = Integer.signum(high.getX() - low.getX());
        dz = Integer.signum(high.getZ() - low.getZ());
        this.actor = actor;
        require(Math.abs(dx) + Math.abs(dz) == 1 && low.getY() == 55
                && low.offset(22 * dx, 6, 22 * dz).equals(high), "Unexpected gallery endpoints");
        report.addProperty("low", low.toShortString());
        report.addProperty("high", high.toShortString());
        report.addProperty("actor", actor.toString());
        report.addProperty("complete", false);
        report.add("samples", samples);
        require(!parent.has(key), "Duplicate gallery walk");
        parent.add(key, report);
    }

    record Reading(Vec3 feet, boolean ground, int tick, String facing) {}

    Reading observeServer(ServerPlayer player) {
        require(player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "Server survival required");
        return observe(player, player.server.getTickCount());
    }

    private Reading observe(Player player, int tick) {
        require(player.getUUID().equals(actor) && player.isAlive() && !player.isPassenger()
                && !player.noPhysics && !player.getAbilities().flying && !player.isFallFlying()
                && !player.isNoGravity() && !player.isSprinting() && !player.isInWater()
                && player.level().dimension().equals(PrisonContent.DIMENSION),
                "Unexpected traveler state");
        String facing = null;
        if (leg == Leg.START) {
            var well = BlockPos.containing(origin).offset(dx * 11, 5, dz * 11);
            var deck = well.offset(dx * 6, 0, dz * 6);
            var level = player.level();
            var direction = Direction.fromDelta(dx, 0, dz);
            for (int step = 1; step <= 6; step++) {
                var at = BlockPos.containing(origin).offset(dx * (2 + step), step - 1, dz * (2 + step));
                require(level.hasChunkAt(at), "Missing stair chunk at " + at);
                var state = level.getBlockState(at);
                require(state.getBlock() instanceof StairBlock && state.getValue(StairBlock.FACING) == direction
                        && state.getValue(StairBlock.HALF) == Half.BOTTOM
                        && state.getValue(StairBlock.SHAPE) == StairsShape.STRAIGHT && state.getFluidState().isEmpty(),
                        (level.isClientSide() ? "Client" : "Server") + " stair at " + at + " was " + state);
                facing = state.getValue(StairBlock.FACING).getName();
            }
            require(level.hasChunkAt(well) && level.hasChunkAt(deck)
                    && level.getBlockState(well).is(Blocks.GLASS)
                    && BuiltInRegistries.BLOCK.getKey(level.getBlockState(deck).getBlock()).toString()
                    .equals("createdeco:industrial_iron_catwalk"), "Expected glass and Deco deck");
        }
        return new Reading(player.position(), player.onGround(), tick, facing);
    }

    private final class Trace {
        private double distance, height = 55;
        private int columns, lastTick = -1;
        private boolean glass, deck;

        void record(Reading reading, JsonObject row, String side) {
            var feet = reading.feet();
            var delta = feet.subtract(origin);
            double along = delta.x * dx + delta.z * dz;
            double across = delta.x * dz - delta.z * dx;
            var point = new JsonArray();
            point.add(feet.x);
            point.add(feet.y);
            point.add(feet.z);
            point.add(reading.ground());
            point.add(reading.tick());
            row.add(side, point);
            if (reading.facing() != null) report.addProperty(side + "StairFacing", reading.facing());
            if (lastTick >= 0) {
                require(this == client ? reading.tick() == lastTick + 1 : reading.tick() >= lastTick,
                        side + " tick discontinuity");
            }
            lastTick = reading.tick();
            // The first stair occupies column 3. Account for contact by the
            // leading edge and a short airborne descent at walking speed.
            double lower = Math.clamp(along + 52.5, 55, 61);
            double upper = Math.clamp(along + 54, 55, 61);
            require(Math.abs(across) <= .35 && along >= -.55 && along <= 22.55
                    && feet.y >= lower - .01 && feet.y <= upper + .01, side + " outside gallery");
            double change = (leg == Leg.DESCEND || leg == Leg.LOW) ? distance - along : along - distance;
            require(change >= -.1 && change <= 1.25 && Math.abs(height - feet.y) <= 1.5,
                    side + " movement discontinuity");
            distance = along;
            height = feet.y;
            int column = (int)Math.round(along);
            if (column >= 0 && column <= 22) columns |= 1 << column;
            if (reading.ground() && Math.abs(height - 61) <= .01) {
                if (column == 11) glass = true;
                if (column == 17) deck = true;
            }
        }

        boolean at(boolean upper, Reading reading) {
            return reading.ground() && Math.abs(height - (upper ? 61 : 55)) <= .01
                    && Math.abs(distance - (upper ? 22 : 0)) <= .55;
        }

        void finishLeg() {
            require(columns == (1 << 23) - 1 && glass && deck, "Incomplete gallery coverage");
            columns = 1 << 22;
            glass = deck = false;
        }
    }

    boolean step(Minecraft mc, Reading remote) {
        var keys = mc.options;
        require(mc.gameMode.getPlayerMode() == GameType.SURVIVAL && keys.getCameraType().isFirstPerson()
                && mc.getCameraEntity() == mc.player && !keys.autoJump().get(), "First-person survival without auto-jump required");
        require(samples.size() < 400, "Gallery walk timeout");
        var input = mc.player.input;
        boolean forward = leg == Leg.ASCEND, backward = leg == Leg.DESCEND;
        var row = new JsonObject();
        samples.add(row);
        row.addProperty("leg", leg.name());
        row.addProperty("yaw", mc.player.getYRot());
        row.addProperty("pitch", mc.player.getXRot());
        row.addProperty("forward", input.up);
        row.addProperty("backward", input.down);
        require(input.up == forward && input.down == backward && !input.left && !input.right
                && !input.jumping && !input.shiftKeyDown, "Unexpected gallery input");
        var local = observe(mc.player, mc.player.tickCount);
        client.record(local, row, "client");
        server.record(remote, row, "server");
        require(local.feet().distanceTo(remote.feet()) <= 1.75, "Divergent gallery walk");
        switch (leg) {
            case START -> {
                require(client.at(false, local) && server.at(false, remote), "Lower landing required");
                leg = Leg.ASCEND;
                keys.keyUp.setDown(true);
            }
            case ASCEND, DESCEND -> {
                if (forward ? client.distance >= 21.7 : client.distance <= .3) {
                    release(mc);
                    stable = 0;
                    leg = forward ? Leg.HIGH : Leg.LOW;
                }
            }
            case HIGH, LOW -> {
                boolean upper = leg == Leg.HIGH;
                stable = client.at(upper, local) && server.at(upper, remote) ? stable + 1 : 0;
                if (stable == 5) {
                    client.finishLeg();
                    server.finishLeg();
                    if (upper) {
                        leg = Leg.DESCEND;
                        keys.keyDown.setDown(true);
                    } else {
                        report.addProperty("complete", true);
                        return true;
                    }
                }
            }
        }
        return false;
    }

    static void release(Minecraft mc) {
        mc.options.keyUp.setDown(false);
        mc.options.keyDown.setDown(false);
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new IllegalStateException(message);
    }
}
