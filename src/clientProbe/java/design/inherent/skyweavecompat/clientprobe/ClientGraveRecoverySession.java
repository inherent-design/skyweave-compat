/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.anti_ad.mc.ipnext.config.LockedSlotsSettings;
import org.anti_ad.mc.ipnext.event.LockedSlotKeeper;
import org.anti_ad.mc.ipnext.event.LockSlotsHandler;
import org.lwjgl.glfw.GLFW;

/** Connected native death/respawn/claim and original multiplayer locked-slot keeper. */
final class ClientGraveRecoverySession {
    private final Minecraft mc = Minecraft.getInstance();
    private final Path root = mc.gameDirectory.toPath();
    private final JsonObject marker, report = new JsonObject();
    private int ticks, sequence, since;
    private String phase = "joining";
    private boolean focused, connecting, respawned, complete;

    ClientGraveRecoverySession() {
        try {
            marker = JsonParser.parseString(Files.readString(root.resolve("grave-client-fixture.json"))).getAsJsonObject();
            require(marker.get("owner").getAsString().equals("skyweave-grave-session"), "Wrong grave client fixture");
        } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
        report.addProperty("scope", "Original TCP death/respawn and native client useItemOn grave claim; arranged fixture geometry/inventory/departure, not hardware or saved-world migration");
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private void tick(ClientTickEvent.Post ignored) {
        if (complete) return;
        try {
            require(++ticks < 2000, "Grave client timed out at " + phase);
            if (!connecting && mc.getOverlay() == null && mc.screen instanceof TitleScreen title) {
                var ready = new JsonObject(); ready.addProperty("pid", ProcessHandle.current().pid()); ready.addProperty("root", root.toRealPath().toString());
                Files.writeString(root.resolve("wingsuit-initial-ready.json"), ready.toString());
                Path admission = root.resolve("wingsuit-initial-focus.json");
                if (!Files.isRegularFile(admission)) return;
                require(Files.size(admission) < 2048, "Focus admission too large");
                var value = JsonParser.parseString(Files.readString(admission)).getAsJsonObject();
                require(value.get("pid").getAsLong() == ProcessHandle.current().pid()
                        && Path.of(value.get("root").getAsString()).toRealPath().equals(root.toRealPath()), "Foreign focus admission");
                if (!focused) { GLFW.glfwFocusWindow(mc.getWindow().getWindow()); focused = true; return; }
                if (!mc.isWindowActive()) return;
                connecting = true;
                String address = "127.0.0.1:" + marker.get("tcpPort").getAsInt();
                ConnectScreen.startConnecting(title, mc, ServerAddress.parseString(address), new ServerData("Owned grave fixture", address, ServerData.Type.OTHER), false, null);
                return;
            }
            Path proof = root.resolve("grave-server-result.json");
            if (Files.isRegularFile(proof) && JsonParser.parseString(Files.readString(proof)).getAsJsonObject().has("error"))
                throw new AssertionError("Server fixture failed: " + Files.readString(proof));
            require(!(mc.screen instanceof DisconnectedScreen), "Grave TCP connection ended early");
            if (mc.screen instanceof DeathScreen && !respawned) { mc.player.respawn(); respawned = true; return; }
            if (mc.player == null || mc.level == null || mc.screen != null || mc.getOverlay() != null) return;
            require(mc.getSingleplayerServer() == null && LockedSlotKeeper.INSTANCE.isMultiPlayer(), "Not the original TCP multiplayer branch");
            require(mc.isWindowActive(), "Grave input lost owned window focus");
            Path statePath = root.resolve("grave-state.json"); if (!Files.isRegularFile(statePath)) return;
            var state = JsonParser.parseString(Files.readString(statePath)).getAsJsonObject();
            String serverPhase = state.get("phase").getAsString();
            if (phase.equals("joining") && serverPhase.equals("ready")) {
                LockedSlotsSettings.INSTANCE.getENABLE_LOCK_SLOTS().setValue(true);
                LockedSlotsSettings.INSTANCE.getLOCKED_SLOTS_ALLOW_PICKUP_INTO_EMPTY().setValue(false);
                LockedSlotsSettings.INSTANCE.getLOCKED_SLOTS_EMPTY_HOTBAR_AS_SEMI_LOCKED().setValue(false);
                LockSlotsHandler.INSTANCE.getLockedInvSlotsStoredValue().clear();
                LockSlotsHandler.INSTANCE.getLockedInvSlotsStoredValue().add(9);
                LockSlotsHandler.INSTANCE.getLockedInvSlotsStoredValue().add(10);
                require(mc.player.getInventory().getItem(9).is(Items.DIAMOND_SWORD), "Initial inventory did not replicate");
                request("die"); phase = "dying";
            } else if (phase.equals("dying") && serverPhase.equals("claim-ready") && respawned) {
                require(mc.player.getInventory().getItem(9).isEmpty(), "Death did not clear original locked slot");
                LockedSlotKeeper.INSTANCE.init();
                report.addProperty("emptyLockedBefore", LockedSlotKeeper.INSTANCE.getEmptyLockedSlots().toString());
                phase = "aiming"; since = ticks;
            } else if (phase.equals("aiming")) {
                var target = new BlockPos(state.get("x").getAsInt(), state.get("y").getAsInt(), state.get("z").getAsInt());
                var point = state.has("aimX") ? new net.minecraft.world.phys.Vec3(state.get("aimX").getAsDouble(),
                        state.get("aimY").getAsDouble(), state.get("aimZ").getAsDouble()) : target.getCenter();
                var direction = point.subtract(mc.player.getEyePosition());
                mc.player.setYRot((float) Math.toDegrees(Math.atan2(-direction.x, direction.z)));
                mc.player.setXRot((float) -Math.toDegrees(Math.atan2(direction.y, Math.hypot(direction.x, direction.z))));
                if (ticks - since >= 5 && mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(target)) {
                    var outcome = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
                    report.addProperty("nativeUseResult", outcome.toString());
                    report.addProperty("nativeRayTarget", target.toShortString());
                    phase = "claiming"; since = ticks;
                }
            } else if (phase.equals("claiming") && serverPhase.equals("claimed") && ticks - since >= 50) {
                var sword = mc.player.getInventory().getItem(9);
                report.addProperty("restoredSlotRetained", sword.is(Items.DIAMOND_SWORD));
                report.addProperty("restoredDamage", sword.getDamageValue());
                report.addProperty("restoredName", sword.getHoverName().getString());
                report.addProperty("emptyLockedAfter", LockedSlotKeeper.INSTANCE.getEmptyLockedSlots().toString());
                request(overflow() ? "overflow" : "pickup"); phase = "pickup"; since = ticks;
            } else if (phase.equals("pickup") && serverPhase.equals("pickup") && ticks - since >= 50) {
                if (!overflow()) require(mc.player.getInventory().getItem(10).isEmpty(), "Ordinary locked-slot prevention bypassed");
                require(!LockedSlotsSettings.INSTANCE.getLOCKED_SLOTS_ALLOW_PICKUP_INTO_EMPTY().getBooleanValue(), "Pickup preference changed");
                require(LockSlotsHandler.INSTANCE.isSlotLocked(9) && LockSlotsHandler.INSTANCE.isSlotLocked(10), "Lock preferences changed");
                report.addProperty("ordinaryPickupControl", overflow() ? "Separate baseline controls; no acquired item overwritten" : "Blocked");
                if (!overflow()) report.addProperty("ordinaryPickupBlocked", true);
                request("finish"); phase = "finishing";
            } else if (phase.equals("finishing") && Files.isRegularFile(proof)) {
                var server = JsonParser.parseString(Files.readString(proof)).getAsJsonObject();
                require(server.get("passed").getAsBoolean(), "Server grave assertions did not pass");
                require(report.get("restoredSlotRetained").getAsBoolean() == marker.get("repair").getAsBoolean(), "Original/repaired locked-slot result differs");
                if (marker.get("repair").getAsBoolean()) require(report.get("restoredDamage").getAsInt() == 71
                        && report.get("restoredName").getAsString().equals("TCP restored sword"), "Restored components differ");
                report.addProperty("passed", true); finish();
            }
        } catch (Throwable failure) {
            failure.printStackTrace(); report.addProperty("passed", false); report.addProperty("error", failure.toString()); finish();
        }
    }

    private void request(String operation) throws java.io.IOException {
        var value = new JsonObject(); value.addProperty("operation", operation); value.addProperty("sequence", ++sequence); value.add("nonce", marker.get("nonce"));
        Path pending = root.resolve("grave-command.pending"); Files.writeString(pending, value.toString());
        Files.move(pending, root.resolve("grave-command.json"), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
    }
    private void finish() {
        complete = true;
        try { Files.writeString(root.resolve("grave-client-result.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report)); }
        catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
        mc.stop();
    }
    private boolean overflow() { return marker.has("overflow") && marker.get("overflow").getAsBoolean(); }
    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
