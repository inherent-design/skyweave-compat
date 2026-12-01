/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import java.nio.file.*;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;
import top.theillusivec4.curios.api.CuriosApi;

/** Native self notification and replication only; never simulates a client break. */
public final class ClientCuriosBreakProbe {
    private static ClientCuriosBreakProbe active;
    private final Minecraft mc = Minecraft.getInstance();
    private final Path root = FMLPaths.GAMEDIR.get();
    private final JsonObject marker, report = new JsonObject();
    private final JsonArray notifications = new JsonArray(), cases = new JsonArray();
    private boolean opened, focused, stopped;
    private int ticks, frames, completed = -1, requested, stable;

    ClientCuriosBreakProbe() {
        try {
            marker = JsonParser.parseString(Files.readString(root.resolve("wingsuit-client-fixture.json"))).getAsJsonObject();
            check(marker.get("owner").getAsString().equals("skyweave-wingsuit-session") && marker.has("equipmentBreak") && marker.has("tcpPort"), "Owned TCP break client required");
            check(root.toRealPath().equals(Path.of(System.getProperty("neighbors.probe.wingsuitRoot")).toRealPath()), "Break client root differs");
            check(marker.get("equipmentBreak").getAsString().equals("repaired") == design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.ACCESSORIES_CURIO_BREAK), "Client break selection differs");
            var enabled = Class.forName("io.wispforest.owo.network.OwoHandshake").getDeclaredField("ENABLED"); enabled.setAccessible(true);
            check(enabled.getBoolean(null), "Native handshake must remain enabled");
        } catch (Exception failure) { throw new IllegalStateException("Refusing unmarked break client", failure); }
        active = this; report.add("marker", marker); report.add("notifications", notifications); report.add("cases", cases);
        report.addProperty("scope", "Native TCP self AccessoryBreak.handlePacket return and exact equipment/cargo replication after controlled server damage. No client damage simulation, tracked peer, hardware input, natural combat wear, disk or full playing cohort acceptance.");
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> { if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) frames++; });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
    }

    public static void notification(int entityId, String slot, int index) {
        var self = active; if (self == null || self.stopped) return;
        var row = new JsonObject(); row.addProperty("entityId", entityId); row.addProperty("slot", slot); row.addProperty("index", index);
        row.addProperty("clientThread", self.mc.isSameThread()); self.notifications.add(row);
    }

    private void tick() {
        if (stopped || mc.getOverlay() != null) return;
        try {
            check(++ticks < 1800, "Break client tick bound exceeded");
            if (!opened && mc.screen instanceof TitleScreen) {
                var ready = new JsonObject(); ready.addProperty("pid", ProcessHandle.current().pid()); ready.addProperty("root", root.toRealPath().toString());
                var readyPath = root.resolve("wingsuit-title-ready.json"); if (!Files.exists(readyPath)) Files.writeString(readyPath, ready.toString());
                var focus = root.resolve("wingsuit-initial-focus.json"); if (!Files.isRegularFile(focus)) return;
                check(Files.size(focus) < 2048, "Break focus admission bound exceeded");
                var admitted = JsonParser.parseString(Files.readString(focus)).getAsJsonObject();
                check(admitted.get("pid").getAsLong() == ProcessHandle.current().pid() && Path.of(admitted.get("root").getAsString()).toRealPath().equals(root.toRealPath()), "Another break client focus owner");
                if (!focused) { GLFW.glfwFocusWindow(mc.getWindow().getWindow()); focused = true; return; }
                if (!mc.isWindowActive()) return;
                opened = true; String address = "127.0.0.1:" + marker.get("tcpPort").getAsInt();
                ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address), new ServerData("Curios break fixture", address, ServerData.Type.OTHER), false, null); return;
            }
            check(!opened || mc.screen == null || !mc.screen.getClass().getSimpleName().endsWith("DisconnectedScreen"), "Break client disconnected before completion");
            if (mc.player == null || mc.level == null || mc.screen != null || frames < 3) return;
            var slots = CuriosApi.getCuriosInventory(mc.player);
            if (slots.isEmpty() || List.of("head", "body", "back").stream().anyMatch(name -> slots.get().getStacksHandler(name).isEmpty())) return;
            var path = root.resolve("wingsuit-server-trace.json"); if (!Files.isRegularFile(path)) return;
            var server = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            check(!server.has("error"), "Break server refused: " + server.get("error"));
            if (!server.has("uuid") || !server.get("uuid").getAsString().equals(mc.player.getStringUUID())) return;
            int sequence = server.get("sequence").getAsInt();
            if (sequence != requested || sequence <= completed || !gear().equals(server.getAsJsonObject("gear"))) { stable = 0; return; }
            if (++stable < 3) return; stable = 0;
            check(notifications.size() == (sequence < 2 ? 0 : 1), "Native self break notification count differs");
            if (sequence >= 2) {
                var notification = notifications.get(0).getAsJsonObject();
                check(notification.get("clientThread").getAsBoolean() && notification.get("entityId").getAsInt() == mc.player.getId()
                        && notification.get("index").getAsInt() == 0 && notification.get("slot").equals(server.get("nativeAccessorySlot")), "Native break packet owner/slot differs");
            }
            var row = new JsonObject(); row.addProperty("step", sequence); row.add("gear", gear()); row.addProperty("notifications", notifications.size()); cases.add(row);
            completed = sequence;
            if (sequence == 3) { check(server.get("passed").getAsBoolean(), "Server break sequence incomplete"); report.add("server", server); report.addProperty("passed", true); stop(); return; }
            var command = new JsonObject(); command.addProperty("sequence", ++requested); command.addProperty("uuid", mc.player.getStringUUID());
            var target = root.resolve("curios-break-command.json"); var temporary = target.resolveSibling("curios-break-command.pending"); Files.writeString(temporary, command.toString()); Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (Throwable failure) { failure.printStackTrace(); report.addProperty("passed", false); report.addProperty("error", failure.toString()); stop(); }
    }

    private JsonObject gear() {
        var out = new JsonObject(); var inventory = CuriosApi.getCuriosInventory(mc.player).orElseThrow(); var ops = RegistryOps.create(JsonOps.INSTANCE, mc.level.registryAccess());
        for (String name : List.of("head", "body", "back")) out.add(name, ItemStack.OPTIONAL_CODEC.encodeStart(ops, inventory.getStacksHandler(name).orElseThrow().getStacks().getStackInSlot(0)).getOrThrow());
        var cargo = new JsonArray(); for (int i = 0; i < mc.player.getInventory().items.size(); i++) cargo.add(ItemStack.OPTIONAL_CODEC.encodeStart(ops, mc.player.getInventory().getItem(i)).getOrThrow());
        out.add("inventory", cargo); return out;
    }
    private void stop() {
        stopped = true; active = null; report.addProperty("ticks", ticks); report.addProperty("worldFrames", frames);
        try { Files.writeString(root.resolve("wingsuit-client-result.json"), report.toString()); } catch (Exception failure) { throw new IllegalStateException("Cannot retain break client result", failure); }
        mc.stop();
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
