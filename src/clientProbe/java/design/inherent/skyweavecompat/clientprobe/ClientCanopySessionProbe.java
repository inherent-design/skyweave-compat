/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.diggydwarff.parachutist.ParachuteState;
import com.google.gson.*;
import java.nio.file.*;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.lwjgl.glfw.GLFW;

/** Real native keyboard toggle and TCP replication; file requests arrange fixture equipment only. */
final class ClientCanopySessionProbe {
    private static final List<String> CASES = List.of("rig", "backpack", "both", "backpack-bound");
    private final Minecraft mc = Minecraft.getInstance();
    private final Path root = FMLPaths.GAMEDIR.get();
    private final JsonObject report = new JsonObject();
    private final JsonArray samples = new JsonArray();
    private JsonObject marker;
    private boolean connected, focusSelected, stopped, capture;
    private int ticks, sequence, caseIndex, frames, keyHeld, stageAt, captureRequests, captureFinished;
    private String stage = "await-title";
    private ItemStack opened = ItemStack.EMPTY;
    private KeyMapping toggle;

    ClientCanopySessionProbe() {
        try {
            marker = JsonParser.parseString(Files.readString(root.resolve("wingsuit-client-fixture.json"))).getAsJsonObject();
            check(marker.get("owner").getAsString().equals("skyweave-canopy-session") && marker.get("canopySession").getAsBoolean(), "Wrong canopy client root");
            for (var id : List.of("skyweave_compat", "parachutist", "travelersbackpack")) {
                var path = net.neoforged.fml.ModList.get().getModFileById(id).getFile().getFilePath();
                check(hash(path).equals(marker.getAsJsonObject("inputs").getAsJsonObject(id).get("sha256").getAsString()), "Actual client archive differs: " + id);
            }
            check(!net.neoforged.fml.ModList.get().isLoaded("dynamic_fps"), "This explicit minimum control requires Dynamic FPS absent");
            report.addProperty("scope", "Original native KeyboardHandler deployment/retraction with actual TCP source replication and source withdrawal; fixture equipment, teleport, camera, and file setup only. No physical hardware, real menu/disk, shared Use, remote viewer, shaders, or full E0 claim");
        } catch (Exception e) { throw new IllegalStateException("Refusing unmarked canopy client", e); }
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
            if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || stopped) return;
            frames++;
            if (capture) {
                capture = false;
                String name = "canopy-" + CASES.get(caseIndex) + (stage.equals("reopened") ? "-reopened" : "") + ".png";
                captureRequests++;
                Screenshot.grab(root.toFile(), name, mc.getMainRenderTarget(), message -> mc.execute(() -> {
                    try { check(Files.size(root.resolve("screenshots").resolve(name)) > 0, "Native screenshot not retained"); }
                    catch (Exception failure) { fail(failure.toString()); return; }
                    captureFinished++;
                    var out = new JsonObject(); out.addProperty("file", "screenshots/" + name); out.addProperty("message", message.getString());
                    report.add("capture-" + name, out);
                }));
            }
        });
    }
    private void tick() {
        if (stopped) return;
        try {
            check(++ticks < 4000, "Canopy client lifetime exceeded");
            check(!(mc.screen instanceof DisconnectedScreen), "Native connection ended before canopy completion; inspect native disconnect reason");
            if (Files.exists(root.resolve("canopy-stop-requested"))) { fail("Caller stopped the owned canopy fixture"); return; }
            if (!connected && mc.screen instanceof TitleScreen title) {
                var ready = new JsonObject(); ready.addProperty("pid", ProcessHandle.current().pid()); ready.addProperty("root", root.toRealPath().toString());
                Files.writeString(root.resolve("wingsuit-initial-ready.json"), ready.toString());
                Path admission = root.resolve("wingsuit-initial-focus.json");
                if (!Files.isRegularFile(admission)) return;
                check(Files.size(admission) < 2048, "Focus admission bound exceeded");
                var value = JsonParser.parseString(Files.readString(admission)).getAsJsonObject();
                check(value.get("pid").getAsLong() == ProcessHandle.current().pid()
                        && Path.of(value.get("root").getAsString()).toRealPath().equals(root.toRealPath()), "Focus admission belongs to another root/process");
                if (!focusSelected) { GLFW.glfwFocusWindow(mc.getWindow().getWindow()); focusSelected = true; return; }
                if (!mc.isWindowActive()) return;
                connected = true; stage = "joining";
                var address = "127.0.0.1:" + marker.get("tcpPort").getAsInt();
                ConnectScreen.startConnecting(title, mc, ServerAddress.parseString(address), new ServerData("Owned canopy fixture", address, ServerData.Type.OTHER), false, null);
                return;
            }
            var stateFile = root.resolve("canopy-state.json"); if (!Files.isRegularFile(stateFile)) return;
            var state = JsonParser.parseString(Files.readString(stateFile)).getAsJsonObject();
            var serverReport = JsonParser.parseString(Files.readString(root.resolve("wingsuit-server-trace.json"))).getAsJsonObject();
            check(!serverReport.has("error"), "Server canopy fixture failed: " + serverReport.get("error"));
            if (stage.equals("finishing")) {
                var terminal = root.resolve("wingsuit-server-trace.json");
                var value = JsonParser.parseString(Files.readString(terminal)).getAsJsonObject();
                if (value.has("error")) throw new AssertionError(value.get("error"));
                if (value.has("passed") && value.get("passed").getAsBoolean() && captureRequests == 6 && captureFinished == captureRequests) { report.addProperty("passed", true); stop(); }
                return;
            }
            if (mc.player == null || mc.level == null || mc.screen != null) return;
            check(mc.isWindowActive() && GLFW.glfwGetWindowAttrib(mc.getWindow().getWindow(), GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE,
                    "Owned canopy window lost focus before gameplay input");
            if (keyHeld > 0 && --keyHeld == 0) key(GLFW.GLFW_RELEASE);
            if (toggle == null) {
                toggle = java.util.Arrays.stream(mc.options.keyMappings).filter(k -> k.getName().equals("key.parachutist.toggle")).findFirst().orElseThrow();
                check(toggle.getKey().getValue() == GLFW.GLFW_KEY_H, "This profile expects native deployment H");
                check(mc.getConnection().hasChannel(design.inherent.skyweavecompat.parachutist.CanopySourcePacket.TYPE), "Actual source channel missing");
                report.addProperty("actualDeploymentKey", toggle.saveString());
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); // Explicit camera setup, not a tested F5 action.
            }
            if (stage.equals("joining") && state.get("phase").getAsString().equals("joined")) { request("begin"); stage = "ready"; return; }
            if (state.get("sequence").getAsInt() != sequence) return;
            String serverPhase = state.get("phase").getAsString();
            if (stage.equals("ready") && serverPhase.equals("ready") && mc.player.fallDistance > .05f && frames > 5
                    && com.diggydwarff.parachutist.WingsuitState.equipped(mc.player).getHoverName().getString().equals(state.get("setupName").getAsString())) {
                press(); stage = "opening"; stageAt = ticks;
            } else if (stage.equals("opening") && serverPhase.equals("opened") && ParachuteState.deployed(mc.player)) {
                opened = expected(state); check(!opened.isEmpty() && ItemStack.matches(opened, ParachuteState.equipped(mc.player)), "Selected source was not actually replicated to client");
                check(ParachuteState.fullyOpen(mc.player) && !mc.player.isFallFlying(), "Client canopy did not immediately replace wing state");
                stage = "opened"; stageAt = ticks; capture = true;
            } else if (stage.equals("opened") && ticks - stageAt > 12) {
                check(ItemStack.matches(opened, ParachuteState.equipped(mc.player)), "Open client source changed");
                if (CASES.get(caseIndex).equals("both")) { request("withdraw"); stage = "closing-loss"; }
                else if (CASES.get(caseIndex).equals("backpack-bound")) { request("add-rig"); stage = "adding-rig"; }
                else { press(); stage = "closing"; }
            } else if (stage.equals("adding-rig") && serverPhase.equals("rig-added") && state.get("phaseTicks").getAsInt() > 10) {
                check(ItemStack.matches(opened, ParachuteState.equipped(mc.player)), "Adding rig changed already-bound client source");
                request("withdraw"); stage = "closing-loss";
            } else if (stage.equals("closing-loss") && serverPhase.equals("retracted") && state.get("phaseTicks").getAsInt() > 20) {
                check(!ParachuteState.deployed(mc.player), "Client retained lost source or automatically failed over");
                press(); stage = "reopening";
            } else if (stage.equals("reopening") && serverPhase.equals("reopened") && ParachuteState.deployed(mc.player)) {
                var replacement = expected(state);
                check(!ItemStack.matches(opened, replacement) && ItemStack.matches(replacement, ParachuteState.equipped(mc.player)), "Fresh press did not replicate the newly selected source");
                opened = replacement; stage = "reopened"; stageAt = ticks; capture = true;
            } else if (stage.equals("reopened") && ticks - stageAt > 12) { press(); stage = "closing"; }
            else if (stage.equals("closing") && serverPhase.equals("case-complete") && !ParachuteState.deployed(mc.player)) {
                if (++caseIndex < CASES.size()) { request("begin"); stage = "ready"; }
                else { request("finish"); stage = "finishing"; }
            }
            var row = new JsonObject(); row.addProperty("tick", ticks); row.addProperty("case", state.get("case").getAsString()); row.addProperty("stage", stage);
            row.addProperty("serverPhase", serverPhase); row.addProperty("clientOpen", ParachuteState.deployed(mc.player));
            check(samples.size() < 2000, "Client canopy journal bound exceeded"); samples.add(row);
        } catch (Throwable failure) { failure.printStackTrace(); fail(failure.toString()); }
    }
    private ItemStack expected(JsonObject state) {
        return ItemStack.OPTIONAL_CODEC.parse(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, mc.player.registryAccess()), state.get("canopy")).getOrThrow();
    }
    private void press() { key(GLFW.GLFW_PRESS); keyHeld = 1; }
    private void key(int action) {
        check(mc.player != null && mc.screen == null && mc.isWindowActive(), "Canopy input no longer has its game/window owner");
        mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), toggle.getKey().getValue(), 0, action, 0);
    }
    private void request(String operation) throws Exception {
        var value = new JsonObject(); value.addProperty("sequence", ++sequence); value.add("nonce", marker.get("nonce"));
        value.addProperty("operation", operation); value.addProperty("case", caseIndex < CASES.size() ? CASES.get(caseIndex) : "complete");
        var pending = root.resolve("canopy-command.pending"); Files.writeString(pending, value.toString());
        Files.move(pending, root.resolve("canopy-command.json"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
    private void fail(String error) { report.addProperty("error", error); stop(); }
    private void stop() {
        stopped = true; report.addProperty("captureRequests", captureRequests); report.addProperty("captureFinished", captureFinished); report.add("samples", samples); report.addProperty("frames", frames); report.addProperty("ticks", ticks);
        try { Files.writeString(root.resolve("wingsuit-client-result.json"), report.toString()); } catch (Exception e) { throw new IllegalStateException(e); }
        // Native shutdown runs from the outer loop after this tick, rather than disconnecting inside ClientTick.
        mc.stop();
    }
    private static String hash(Path path) throws Exception { return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))); }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
