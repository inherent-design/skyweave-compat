/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/** Actual receiving client and native integrated server; no substitute client vehicle or forced ride. */
final class ClientCarryOnAttachmentProbe {
    private final Minecraft mc = Minecraft.getInstance();
    private final CarryOnPlacingClientReview placing = Boolean.getBoolean("skyweave_compat.probe.carryonPlacing") ? new CarryOnPlacingClientReview() : null;
    private final boolean repaired = Boolean.getBoolean("skyweave_compat.probe.carryonExpectedSync");
    private final JsonObject result = new JsonObject();
    private final JsonArray frames = new JsonArray();
    private int phase, ticks, entityId;
    private String lastInitialScreen;
    private final JsonArray initialScreens = new JsonArray();
    private UUID entityUuid;
    private ServerPlayer placer;
    private Vec3 previousPosition, previousVelocity, movementStart;
    private GameType previousMode;
    private CameraType previousCamera;
    private boolean previousFlying, previousPause, arranged, cleaned;
    private float previousYaw, previousPitch;
    private net.minecraft.nbt.ListTag originalInventory;
    private float originalHealth;

    JsonObject tick() throws Exception {
        if (placing != null) return placing.tick();
        require(++ticks < 500, "Receiving-client case deadline expired at phase " + phase + "; screen=" + (mc.screen == null ? "none" : mc.screen.getClass().getName()));
        if (phase == 0) {
            require(java.nio.file.Files.isRegularFile(mc.gameDirectory.toPath().resolve("carryon-review-fixture.json")), "Missing exact owned CarryOn fixture marker");
            result.add("initialScreens", initialScreens);
            String screen = mc.screen == null ? "none" : mc.screen.getClass().getName();
            if (!screen.equals(lastInitialScreen)) {
                require(initialScreens.size() < 16, "Initial menu changed too often");
                var observed = new JsonObject(); observed.addProperty("screen", screen); observed.addProperty("tick", ticks);
                initialScreens.add(observed); lastInitialScreen = screen; persist();
            }
            // Wait for the actual loading/menu owner. Never dismiss a human pause or confirmation.
            if (mc.screen != null) return null;
            require(!mc.options.keyUp.isDown() && !mc.options.keyJump.isDown() && !mc.options.keyShift.isDown(), "Movement input is already held");
            result.add("frames", frames); result.addProperty("expectedRepair", repaired);
            previousCamera = mc.options.getCameraType(); previousPause = mc.options.pauseOnLostFocus;
            mc.options.pauseOnLostFocus = false; mc.setScreen(null);
            server(() -> {
                var actor = actor(); previousPosition = actor.position(); previousVelocity = actor.getDeltaMovement(); previousMode = actor.gameMode.getGameModeForPlayer();
                previousFlying = actor.getAbilities().flying; previousYaw = actor.getYRot(); previousPitch = actor.getXRot();
                var before = actor.saveWithoutId(new net.minecraft.nbt.CompoundTag());
                originalInventory = before.getList("Inventory", net.minecraft.nbt.Tag.TAG_COMPOUND).copy(); originalHealth = actor.getHealth();
                result.addProperty("actorBefore", before.toString()); arranged = true; persist();
                actor.setGameMode(GameType.CREATIVE); actor.getAbilities().flying = false; actor.onUpdateAbilities();
                actor.connection.teleport(256.5, -60, 128.5, 180, 0); return true;
            }).get(); phase = 1; ticks = 0; return null;
        }
        if (phase == 1) {
            if (ticks < 50 || mc.player.distanceToSqr(256.5, -60, 128.5) > 1 || mc.level.getBlockState(new BlockPos(256, -61, 128)).isAir()) return null;
            server(() -> {
                var level = mc.getSingleplayerServer().overworld(); var target = actor();
                require(target.getPassengers().isEmpty(), "Receiver already has native passengers");
                placer = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes("ordered-carry-placer".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "CarryPlacer"));
                placer.setPos(258, -60, 128.5);
                var manager = Class.forName("tschipp.carryon.common.carry.CarryOnDataManager");
                var data = manager.getMethod("getCarryData", Player.class).invoke(null, placer);
                require(!(boolean)data.getClass().getMethod("isCarrying").invoke(data), "Placer has an older unresolved carry");
                var bee = EntityType.BEE.create(level); require(bee != null, "Native bee missing");
                bee.setCustomName(Component.literal("CarryOn receiver qualification")); bee.setPos(258, -60, 128.5); entityUuid = bee.getUUID(); result.addProperty("ownedEntityUuid", entityUuid.toString()); persist();
                data.getClass().getMethod("setEntity", Entity.class).invoke(data, bee);
                Class.forName("tschipp.carryon.common.carry.PlacementHandler").getMethod("tryStackEntity", ServerPlayer.class, Entity.class).invoke(null, placer, target);
                var placed = level.getEntity(entityUuid); require(placed != null && placed.getVehicle() == target, "Original server placement/mount failed");
                require(!(boolean)data.getClass().getMethod("isCarrying").invoke(data), "Successful placement retained carrying state");
                entityId = placed.getId(); result.addProperty("entityId", entityId); result.addProperty("entityUuid", entityUuid.toString());
                result.addProperty("serverVehicleUuid", target.getUUID().toString()); persist(); return true;
            }).get(); phase = 2; ticks = 0; return null;
        }
        if (phase == 2) {
            if (ticks < 30 || mc.level.getEntity(entityId) == null) return null;
            var bee = mc.level.getEntity(entityId); boolean attached = bee.getVehicle() == mc.player;
            result.addProperty("clientAttachedBeforeMovement", attached);
            require(attached == repaired, "Receiving-client baseline/changed vehicle differs from declared case");
            require(mc.screen == null, "Receiving client has an active menu before owned movement");
            movementStart = mc.player.position(); mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), mc.options.keyUp.getKey().getValue(), 0, GLFW.GLFW_PRESS, 0);
            phase = 3; ticks = 0; return null;
        }
        if (phase == 3) {
            require(mc.screen == null, "Receiving client movement interrupted by a menu");
            var bee = mc.level.getEntity(entityId); require(bee != null, "Tracked bee disappeared");
            if (ticks % 5 == 0) {
                var row = new JsonObject(); row.addProperty("tick", ticks); row.addProperty("clientPlayer", mc.player.position().toString());
                row.addProperty("clientBee", bee.position().toString()); row.addProperty("clientAttached", bee.getVehicle() == mc.player);
                row.add("server", server(() -> { var observed = new JsonObject(); var b = actor().serverLevel().getEntity(entityUuid);
                    require(b != null && b.getVehicle() == actor(), "Native server mount was lost");
                    observed.addProperty("player", actor().position().toString()); observed.addProperty("bee", b.position().toString()); return observed; }).get()); frames.add(row);
            }
            if (ticks < 30) return null;
            mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), mc.options.keyUp.getKey().getValue(), 0, GLFW.GLFW_RELEASE, 0);
            result.addProperty("movementDistance", mc.player.position().distanceTo(movementStart));
            require(mc.player.position().distanceTo(movementStart) > 1.5, "Native receiver did not move meaningfully");
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); phase = 4; ticks = 0; return null;
        }
        if (phase == 4) {
            if (ticks < 12) return null;
            var bee = mc.level.getEntity(entityId); require(bee != null && (bee.getVehicle() == mc.player) == repaired, "Receiver relationship changed after settle");
            if (repaired) require(bee.position().distanceTo(mc.player.position()) < 3, "Attached bee did not follow the receiving player");
            net.minecraft.client.Screenshot.grab(mc.gameDirectory, "carryon-receiver-" + (repaired ? "changed" : "original") + ".png", mc.getMainRenderTarget(), ignored -> {});
            cleanup(); phase = 5; ticks = 0; return null;
        }
        if (ticks < 30) return null;
        require(mc.level.getEntity(entityId) == null && mc.player.getPassengers().isEmpty() && !mc.options.keyUp.isDown(), "Receiver cleanup did not settle");
        require(mc.player.position().distanceTo(previousPosition) < 1, "Receiver did not return to its original position");
        result.addProperty("resetClean", true); result.addProperty("passed", true); persist();
        result.addProperty("scope", "Actual receiving Minecraft client, original integrated-server CarryOn placement from an arranged native FakePlayer carry, real client movement callback and server/receiver relationship observations. No placing-client render, remote TCP, arbitrary entities, permission acquisition, or pickup claim."); return result;
    }
    JsonObject fail(Throwable failure) {
        if (placing != null) return placing.fail(failure);
        result.addProperty("passed", false); result.addProperty("error", failure.toString());
        try { if (placing != null) placing.cleanup(); else cleanup(); result.addProperty("failureResetClean", true); }
        catch (Throwable reset) { result.addProperty("failureResetClean", false); result.addProperty("resetError", reset.toString()); }
        try { persist(); } catch (Exception write) { result.addProperty("progressWriteError", write.toString()); }
        return result;
    }
    private void cleanup() throws Exception {
        if (cleaned) return;
        mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), mc.options.keyUp.getKey().getValue(), 0, GLFW.GLFW_RELEASE, 0);
        try {
        if (arranged) server(() -> {
            var actor = actor();
            if (entityUuid != null) {
                var bee = actor.serverLevel().getEntity(entityUuid);
                if (bee != null) {
                    require(bee.getType() == EntityType.BEE && bee.getCustomName() != null && bee.getCustomName().getString().equals("CarryOn receiver qualification"), "Owned receiver entity changed before reset");
                    bee.discard();
                }
            }
            actor.setGameMode(previousMode); actor.getAbilities().flying = previousFlying; actor.onUpdateAbilities();
            actor.connection.teleport(previousPosition.x, previousPosition.y, previousPosition.z, previousYaw, previousPitch);
            actor.setDeltaMovement(previousVelocity); actor.hurtMarked = true;
            var after = actor.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            require(originalInventory.equals(after.getList("Inventory", net.minecraft.nbt.Tag.TAG_COMPOUND)), "Receiver inventory changed");
            require(actor.getHealth() == originalHealth, "Receiver health changed");
            if (placer != null) {
                var data = Class.forName("tschipp.carryon.common.carry.CarryOnDataManager").getMethod("getCarryData", Player.class).invoke(null, placer);
                require(!(boolean)data.getClass().getMethod("isCarrying").invoke(data), "Placer retains an unresolved carry; inspect before retry");
            }
            return true;
        }).get();
        } finally {
            if (previousCamera != null) { mc.options.setCameraType(previousCamera); mc.options.pauseOnLostFocus = previousPause; }
        }
        cleaned = true;
    }
    private void persist() throws java.io.IOException {
        result.addProperty("phase", phase); result.addProperty("ticks", ticks);
        ProbeStateFiles.write(mc.gameDirectory.toPath().resolve("carryon-review-progress.json"), result.toString());
    }
    private <T> java.util.concurrent.CompletableFuture<T> server(java.util.concurrent.Callable<T> action) {
        return mc.getSingleplayerServer().submit(() -> {
            try { return action.call(); }
            catch (Exception failure) { throw new IllegalStateException("CarryOn observer server action failed", failure); }
        });
    }
    private ServerPlayer actor() { return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); }
    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
