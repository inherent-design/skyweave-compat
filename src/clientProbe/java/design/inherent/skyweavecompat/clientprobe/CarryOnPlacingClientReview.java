/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;

/** Actual placing client observes native tracking; receiver uses a mock server endpoint, not a second client. */
final class CarryOnPlacingClientReview {
    private final Minecraft mc = Minecraft.getInstance();
    private final JsonObject result = new JsonObject();
    private final JsonArray frames = new JsonArray();
    private ServerPlayer receiver;
    private EmbeddedChannel channel;
    private UUID entityUuid;
    private int phase, ticks, entityId, receiverId;
    private boolean cleaned, actorArranged;
    private net.minecraft.world.phys.Vec3 priorPosition, priorVelocity;
    private float priorYaw, priorPitch;
    private GameType priorMode;
    private boolean priorFlying;
    private net.minecraft.nbt.ListTag priorInventory;
    private net.minecraft.client.CameraType priorCamera;

    JsonObject tick() throws Exception {
        require(++ticks < 300, "Placing-client deadline at phase " + phase);
        require(mc.screen == null, "Placing-client action interrupted by a menu");
        if (phase == 0) {
            result.add("frames", frames); priorCamera = mc.options.getCameraType();
            server(() -> {
                var p = actor(); priorPosition = p.position(); priorVelocity = p.getDeltaMovement(); priorYaw = p.getYRot(); priorPitch = p.getXRot();
                priorMode = p.gameMode.getGameModeForPlayer(); priorFlying = p.getAbilities().flying;
                priorInventory = p.getInventory().save(new net.minecraft.nbt.ListTag()).copy();
                result.addProperty("actorPositionBefore", priorPosition.toString()); result.addProperty("inventoryBefore", priorInventory.toString());
                actorArranged = true; p.setGameMode(GameType.CREATIVE); p.getAbilities().flying = false; p.onUpdateAbilities();
                p.connection.teleport(256.5, -60, 128.5, -90, 0); return true;
            }).get(); mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); phase = 10; ticks = 0; persist(); return null;
        }
        if (phase == 10) {
            if (ticks < 40 || mc.player.distanceToSqr(256.5, -60, 128.5) > .25) return null;
            require(mc.level.getBlockState(new net.minecraft.core.BlockPos(256, -61, 128)).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK), "Placing client lacks the recorded native flat-world grass floor");
            server(() -> {
                var server = mc.getSingleplayerServer(); var actor = actor(); var level = actor.serverLevel();
                var info = ClientInformation.createDefault();
                var cookie = new CommonListenerCookie(new GameProfile(UUID.randomUUID(), "CarryReceiver"), 0, info, false,
                        net.neoforged.neoforge.network.connection.ConnectionType.NEOFORGE);
                receiver = new ServerPlayer(server, level, cookie.gameProfile(), info);
                var connection = new Connection(PacketFlow.SERVERBOUND); channel = new EmbeddedChannel(connection);
                net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
                server.getPlayerList().placeNewPlayer(connection, receiver, cookie);
                receiver.setGameMode(GameType.CREATIVE); receiver.getAbilities().flying = true;
                receiver.teleportTo(actor.getX() + 2, actor.getY(), actor.getZ()); level.getChunkSource().move(receiver);
                receiverId = receiver.getId(); result.addProperty("receiverUuid", receiver.getUUID().toString());
                return true;
            }).get(); phase = 1; ticks = 0; persist(); return null;
        }
        if (phase == 1) {
            var target = mc.level.getEntity(receiverId);
            if (ticks < 40 || target == null || target.distanceToSqr(258.5, -60, 128.5) > .25 || target.tickCount < 5) return null;
            result.addProperty("receiverClientReadyPosition", target.position().toString()); result.addProperty("receiverClientReadyTicks", target.tickCount);
            server(() -> {
                var actor = actor(); var level = actor.serverLevel();
                var data = data(actor); require(!(boolean)data.getClass().getMethod("isCarrying").invoke(data), "Actual placer has unresolved carry");
                var bee = EntityType.BEE.create(level); require(bee != null, "Native bee absent");
                bee.setCustomName(Component.literal("CarryOn placing qualification")); bee.setPos(receiver.position());
                entityUuid = bee.getUUID(); result.addProperty("entityUuid", entityUuid.toString());
                data.getClass().getMethod("setEntity", Entity.class).invoke(data, bee);
                Class.forName("tschipp.carryon.common.carry.PlacementHandler").getMethod("tryStackEntity", ServerPlayer.class, Entity.class).invoke(null, actor, receiver);
                var placed = level.getEntity(entityUuid); require(placed != null && placed.getVehicle() == receiver, "Native placing mount failed");
                require(!(boolean)data.getClass().getMethod("isCarrying").invoke(data), "Successful actual placer retained carry");
                entityId = placed.getId(); return true;
            }).get(); phase = 5; ticks = 0; persist(); return null;
        }
        if (phase == 5) {
            if (ticks < 30 || mc.level.getEntity(entityId) == null) return null;
            require(mc.level.getEntity(entityId).getVehicle() == mc.level.getEntity(receiverId), "Actual placing client lacks native tracked mount");
            phase = 2; ticks = 0; return null;
        }
        if (phase == 2) {
            server(() -> { receiver.setPos(receiver.getX() + .15, receiver.getY(), receiver.getZ()); receiver.serverLevel().getChunkSource().move(receiver); return true; }).get();
            var bee = mc.level.getEntity(entityId); var target = mc.level.getEntity(receiverId);
            require(bee != null && target != null && bee.getVehicle() == target, "Placing-client attachment lost during receiver movement");
            if (ticks % 5 == 0) {
                var row = new JsonObject(); row.addProperty("tick", ticks); row.addProperty("clientReceiver", target.position().toString());
                row.addProperty("clientBee", bee.position().toString()); row.addProperty("attached", true); row.addProperty("clientBeeTicks", bee.tickCount); row.addProperty("clientReceiverTicks", target.tickCount);
                row.add("server", server(() -> { var a = new JsonObject(); var b = actor().serverLevel().getEntity(entityUuid);
                    a.addProperty("receiver", receiver.position().toString()); a.addProperty("bee", b == null ? "absent" : b.position().toString());
                    a.addProperty("attached", b != null && b.getVehicle() == receiver); return a; }).get()); frames.add(row); persist();
            }
            if (ticks < 30) return null;
            result.addProperty("nativeReceiverMovement", 4.5); phase = 3; ticks = 0; return null;
        }
        if (phase == 3) {
            if (ticks < 15) return null;
            var bee = mc.level.getEntity(entityId); var target = mc.level.getEntity(receiverId);
            result.addProperty("finalClientReceiver", target == null ? "absent" : target.position().toString());
            result.addProperty("finalClientBee", bee == null ? "absent" : bee.position().toString()); persist();
            require(bee != null && target != null && bee.getVehicle() == target && bee.position().distanceTo(target.position()) < 3, "Placing-client tracked attachment did not settle: " + result);
            net.minecraft.client.Screenshot.grab(mc.gameDirectory, "carryon-placing.png", mc.getMainRenderTarget(), ignored -> {});
            cleanup(); phase = 4; ticks = 0; return null;
        }
        if (ticks < 25) return null;
        require(mc.level.getEntity(entityId) == null && mc.level.getEntity(receiverId) == null, "Owned placing entity/player did not retire on client");
        result.addProperty("passed", true); result.addProperty("resetClean", true);
        result.addProperty("scope", "Actual placing client and original native tracking of an arranged server receiver, same native CarryOn handler and 4.5-block movement. Receiver endpoint is mocked; receiving client is qualified in the separate actual-client case. No simultaneous two-client TCP or pickup/input claim."); persist(); return result;
    }

    JsonObject fail(Throwable failure) {
        result.addProperty("passed", false); result.addProperty("error", failure.toString());
        try { persist(); cleanup(); result.addProperty("failureResetClean", true); }
        catch (Throwable reset) { result.addProperty("failureResetClean", false); result.addProperty("resetError", reset.toString()); }
        try { persist(); } catch (Exception write) { result.addProperty("progressWriteError", write.toString()); }
        return result;
    }
    void cleanup() throws Exception {
        if (cleaned) return;
        server(() -> {
            if (entityUuid != null) {
                var bee = actor().serverLevel().getEntity(entityUuid);
                if (bee != null) {
                    require(bee.getType() == EntityType.BEE && bee.getCustomName() != null && bee.getCustomName().getString().equals("CarryOn placing qualification"), "Owned placing bee changed before cleanup");
                    bee.discard();
                }
            }
            require(!(boolean)data(actor()).getClass().getMethod("isCarrying").invoke(data(actor())), "Unresolved placer carry retained for inspection");
            if (receiver != null) mc.getSingleplayerServer().getPlayerList().remove(receiver);
            if (actorArranged) {
                var p = actor(); require(p.getInventory().save(new net.minecraft.nbt.ListTag()).equals(priorInventory), "Placing actor inventory changed");
                p.setGameMode(priorMode); p.getAbilities().flying = priorFlying; p.onUpdateAbilities();
                p.connection.teleport(priorPosition.x, priorPosition.y, priorPosition.z, priorYaw, priorPitch); p.setDeltaMovement(priorVelocity); p.hurtMarked = true;
            }
            return true;
        }).get();
        if (channel != null) channel.finishAndReleaseAll();
        if (priorCamera != null) mc.options.setCameraType(priorCamera);
        cleaned = true;
    }
    private Object data(Player player) throws Exception {
        return Class.forName("tschipp.carryon.common.carry.CarryOnDataManager").getMethod("getCarryData", Player.class).invoke(null, player);
    }
    private void persist() throws java.io.IOException {
        result.addProperty("phase", phase); result.addProperty("ticks", ticks);
        ProbeStateFiles.write(mc.gameDirectory.toPath().resolve("carryon-placing-progress.json"), result.toString());
    }
    private <T> java.util.concurrent.CompletableFuture<T> server(java.util.concurrent.Callable<T> action) {
        return mc.getSingleplayerServer().submit(() -> { try { return action.call(); } catch (Exception error) { throw new IllegalStateException(error); } });
    }
    private ServerPlayer actor() { return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); }
    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
