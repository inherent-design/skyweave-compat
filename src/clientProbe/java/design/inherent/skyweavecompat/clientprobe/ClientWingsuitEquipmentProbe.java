/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.phys.HitResult;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;
import top.theillusivec4.curios.api.CuriosApi;

/** Original mouse/key callbacks and replicated native equipment; no direct item Use or equip calls. */
public final class ClientWingsuitEquipmentProbe {
    private static ClientWingsuitEquipmentProbe active;
    private static final List<String> MODES = List.of("main-body", "main-pass-off-potion", "off-body-swap", "retired-main-off-potion", "main-potion-off-wing", "retired-drink-off-potion", "cancelled-pass-wing", "cancelled-fail-wing");
    private final Minecraft mc = Minecraft.getInstance();
    private final Path root = FMLPaths.GAMEDIR.get();
    private final JsonObject marker, report = new JsonObject();
    private final JsonArray cases = new JsonArray(), inputs = new JsonArray(), nativeCalls = new JsonArray(), nativeEvents = new JsonArray();
    private final java.lang.reflect.Method onPress;
    private boolean opened, focused, stopped, requested, crouchSent, inputSent, mouseDown;
    private int ticks, frames, sequence, completed, heldUntil, caseTicks;

    ClientWingsuitEquipmentProbe() {
        try {
            marker = JsonParser.parseString(Files.readString(root.resolve("wingsuit-client-fixture.json"))).getAsJsonObject();
            check(marker.get("owner").getAsString().equals("skyweave-wingsuit-session") && marker.get("equipment").getAsBoolean(), "Wrong connected equipment marker");
            check(marker.get("equipmentCaseCount").getAsInt() == MODES.size(), "Declared client equipment case roster differs");
            check(root.toRealPath().equals(Path.of(System.getProperty("neighbors.probe.wingsuitRoot")).toRealPath()), "Equipment shared root differs");
            check(mc.getUser().getName().equals("E0WingProbe"), "Unexpected equipment profile");
            for (var p : Map.of("skyweave_compat", "productSha256", "parachutist", "providerSha256").entrySet())
                check(hash(ModList.get().getModFileById(p.getKey()).getFile().getFilePath()).equals(marker.get(p.getValue()).getAsString()), "Loaded equipment archive differs: " + p.getKey());
            check(marker.get("wingsuitOnly").getAsBoolean() == design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.PARACHUTIST_WINGSUIT_ONLY), "Client equipment policy differs");
            check(!ModList.get().isLoaded("dynamic_fps"), "Connected equipment minimum requires Dynamic FPS absence");
            var enabled = Class.forName("io.wispforest.owo.network.OwoHandshake").getDeclaredField("ENABLED"); enabled.setAccessible(true);
            check(enabled.getBoolean(null), "Native library handshake must stay enabled");
            report.addProperty("owoHandshakeEnabled", true);
            onPress = MouseHandler.class.getDeclaredMethod("onPress", long.class, int.class, int.class, int.class); onPress.setAccessible(true);
        } catch (Exception e) { throw new IllegalStateException("Refusing unmarked equipment client", e); }
        report.add("marker", marker); report.add("cases", cases); report.add("inputs", inputs); report.add("nativeUseCalls", nativeCalls); report.add("nativeRightClickEvents", nativeEvents); active = this;
        report.addProperty("scope", "Original native MouseHandler right-click and keyboard Sneak callbacks, native hand loop/prediction/packets, and replicated full item components; no direct client game-mode Use/equip, equipment GUI, flight or disk proof.");
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent e) -> { if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) frames++; });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, true,
                (net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem e) -> {
                    if (stopped || e.getEntity() != mc.player) return;
                    check(nativeEvents.size() < 32, "Client native event diagnostic bound exceeded");
                    var row = new JsonObject(); row.addProperty("hand", e.getHand().name()); row.addProperty("cancelled", e.isCanceled());
                    row.addProperty("cancellationResult", e.getCancellationResult().name()); row.add("gear", gear()); nativeEvents.add(row);
                });
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, false,
                (net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem e) -> {
                    if (stopped || e.getEntity() != mc.player || completed >= MODES.size() || e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
                    String mode = MODES.get(completed);
                    if (!mode.equals("cancelled-pass-wing") && !mode.equals("cancelled-fail-wing")) return;
                    e.setCancellationResult(mode.equals("cancelled-pass-wing") ? net.minecraft.world.InteractionResult.PASS : net.minecraft.world.InteractionResult.FAIL); e.setCanceled(true);
                });
    }

    private void tick() {
        if (stopped || mc.getOverlay() != null) return;
        try {
            check(++ticks < 2000, "Connected equipment tick bound exceeded");
            if (opened && mc.screen != null && mc.screen.getClass().getSimpleName().endsWith("DisconnectedScreen"))
                throw new AssertionError("Equipment connection refused: " + mc.screen.getNarrationMessage().getString());
            if (!opened && mc.screen instanceof TitleScreen) {
                var ready = root.resolve("wingsuit-title-ready.json");
                if (!Files.exists(ready)) { var row = new JsonObject(); row.addProperty("pid", ProcessHandle.current().pid()); row.addProperty("root", root.toRealPath().toString()); row.addProperty("windowFocused", mc.isWindowActive()); Files.writeString(ready, row.toString()); }
                var path = root.resolve("wingsuit-initial-focus.json"); if (!Files.isRegularFile(path)) return;
                check(Files.size(path) < 2048, "Equipment focus admission bound exceeded");
                var admitted = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                check(admitted.get("pid").getAsLong() == ProcessHandle.current().pid() && Path.of(admitted.get("root").getAsString()).toRealPath().equals(root.toRealPath()), "Another process focus admission");
                if (!focused) { GLFW.glfwFocusWindow(mc.getWindow().getWindow()); focused = true; return; }
                if (!mc.isWindowActive()) return;
                opened = true;
                if (marker.has("tcpPort")) {
                    String address = "127.0.0.1:" + marker.get("tcpPort").getAsInt();
                    ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address), new ServerData("Equipment fixture", address, ServerData.Type.OTHER), false, null);
                } else {
                    check(!Files.exists(root.resolve("saves/wingsuit-session")), "Fresh owned equipment world required");
                    mc.createWorldOpenFlows().createFreshLevel("wingsuit-session", new LevelSettings("Equipment session", GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                            new WorldOptions(42, false, false), registries -> registries.registryOrThrow(Registries.WORLD_PRESET).get(ResourceLocation.withDefaultNamespace("flat")).createWorldDimensions(), mc.screen);
                }
                return;
            }
            if (mc.player == null || mc.level == null || frames < 3 || mc.screen != null) return;
            if (!mc.isWindowActive()) {
                report.addProperty("focusLostAtTick", ticks); report.addProperty("glfwFocused", GLFW.glfwGetWindowAttrib(mc.getWindow().getWindow(), GLFW.GLFW_FOCUSED));
                ClientWingsuitSessionProbe.observeForegroundOwner(report);
                throw new AssertionError("Connected equipment window lost focus; no mid-scene recovery");
            }
            check(!mc.isPaused(), "Equipment client paused");
            if (mouseDown && ticks >= heldUntil) { mouse(GLFW.GLFW_RELEASE); mouseDown = false; }
            var path = root.resolve("wingsuit-server-state.json"); if (!Files.isRegularFile(path)) return;
            var state = JsonParser.parseString(Files.readString(path)).getAsJsonObject(); check(!state.has("error"), "Equipment server failed: " + state);
            String phase = state.get("phase").getAsString(); int count = state.get("completedCases").getAsInt();
            if (phase.equals("case-complete") && count > completed) {
                check(++caseTicks < 180, "Native equipment replication did not settle");
                if (mouseDown || !gear().equals(state.getAsJsonObject("expected")) || mc.player.isUsingItem()) return;
                var row = new JsonObject(); row.addProperty("mode", MODES.get(completed)); row.add("clientAfter", gear()); row.addProperty("worldFrames", frames); row.addProperty("clientUsingItem", mc.player.isUsingItem());
                row.addProperty("nativeUseReleased", !mc.options.keyUse.isDown()); check(!mc.options.keyUse.isDown(), "Native mouse release did not reach Use mapping"); cases.add(row);
                completed = count; requested = false;
            }
            if ((phase.equals("ready") || phase.equals("case-complete")) && !requested) {
                if (completed == MODES.size()) { send("finish", "none"); requested = true; return; }
                send("start", MODES.get(completed)); requested = true; crouchSent = inputSent = false; caseTicks = 0; return;
            }
            if (phase.equals("armed")) {
                check(++caseTicks < 160, "Client equipment input precondition deadline exceeded");
                boolean sneak = state.get("requestedCrouch").getAsBoolean();
                if (!crouchSent) { mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), GLFW.GLFW_KEY_LEFT_SHIFT, 0, sneak ? GLFW.GLFW_PRESS : GLFW.GLFW_RELEASE, 0); crouchSent = true; return; }
                if (!inputSent && gear().equals(state.getAsJsonObject("before")) && mc.player.isShiftKeyDown() == sneak && state.get("shift").getAsBoolean() == sneak && mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.MISS) {
                    check(!mc.player.isUsingItem(), "A previous native Use is still active");
                    String actual = io.wispforest.accessories.api.AccessoriesCapability.get(mc.player).getHolder().equipControl().name();
                    check(actual.equals(state.get("equipControl").getAsString()), "Client/server native equipment preference differs");
                    var row = new JsonObject(); row.addProperty("mode", MODES.get(completed)); row.addProperty("clientTick", ticks); row.addProperty("nativeEquipControl", actual); row.addProperty("sneak", sneak); row.addProperty("hitResult", mc.hitResult.getType().name()); row.add("before", gear()); inputs.add(row);
                    mouse(GLFW.GLFW_PRESS); mouseDown = true; heldUntil = ticks + 1; inputSent = true;
                }
            }
            if (phase.equals("complete")) {
                var server = JsonParser.parseString(Files.readString(root.resolve("wingsuit-server-trace.json"))).getAsJsonObject();
                check(server.get("passed").getAsBoolean() && server.get("memoryConnection").getAsBoolean() == !marker.has("tcpPort"), "Native equipment transport/server proof differs");
                check(completed == MODES.size() && cases.size() == MODES.size() && inputs.size() == MODES.size() && frames > 20, "Incomplete equipment input/render progression");
                report.addProperty("passed", true); stop();
            }
        } catch (Throwable failure) { failure.printStackTrace(); report.addProperty("passed", false); report.addProperty("error", failure.toString()); stop(); }
    }

    private JsonObject gear() {
        var p = mc.player; var inv = CuriosApi.getCuriosInventory(p).orElseThrow(); var out = new JsonObject();
        out.add("body", stack(inv.getStacksHandler("body").orElseThrow().getStacks().getStackInSlot(0)));
        out.add("back", stack(inv.getStacksHandler("back").orElseThrow().getStacks().getStackInSlot(0)));
        out.add("chest", stack(p.getItemBySlot(EquipmentSlot.CHEST))); out.add("main", stack(p.getMainHandItem())); out.add("off", stack(p.getOffhandItem()));
        var other = new JsonArray(); for (int i = 0; i < p.getInventory().items.size(); i++) if (i != p.getInventory().selected) other.add(stack(p.getInventory().getItem(i)));
        out.add("otherInventory", other); out.add("cursor", stack(p.inventoryMenu.getCarried())); return out;
    }
    private JsonElement stack(ItemStack value) { return ItemStack.OPTIONAL_CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, mc.player.registryAccess()), value).getOrThrow(); }
    public static void nativeUse(net.minecraft.world.entity.player.Player actor, net.minecraft.world.InteractionHand hand,
            net.minecraft.world.InteractionResult result, boolean after) {
        var self = active;
        if (self == null || self.stopped || actor != self.mc.player || !self.mc.isSameThread()) return;
        check(self.nativeCalls.size() < 64, "Client native Use diagnostic bound exceeded");
        var row = new JsonObject(); row.addProperty("mode", self.completed < MODES.size() ? MODES.get(self.completed) : "complete");
        row.addProperty("hand", hand.name()); row.addProperty("return", after); row.addProperty("clientTick", self.ticks);
        if (after) row.addProperty("result", result.name()); row.add("gear", self.gear()); self.nativeCalls.add(row);
    }
    private void mouse(int action) throws Exception { check(mc.screen == null && mc.player != null, "Equipment mouse callback has no game owner"); onPress.invoke(mc.mouseHandler, mc.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_RIGHT, action, 0); }
    private void send(String operation, String mode) throws Exception { var row = new JsonObject(); row.addProperty("sequence", ++sequence); row.addProperty("operation", operation); row.addProperty("case", mode); var target = root.resolve("wingsuit-command.json"); var temporary = target.resolveSibling("wingsuit-command.pending"); Files.writeString(temporary, row.toString()); Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
    private void stop() {
        stopped = true;
        try { if (mc.player != null && mc.screen == null) { mouse(GLFW.GLFW_RELEASE); mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), GLFW.GLFW_KEY_LEFT_SHIFT, 0, GLFW.GLFW_RELEASE, 0); } }
        catch (Exception e) { report.addProperty("releaseError", e.toString()); report.addProperty("passed", false); }
        report.addProperty("ticks", ticks); report.addProperty("worldFrames", frames);
        try { Files.writeString(root.resolve("wingsuit-client-result.json"), report.toString()); } catch (Exception e) { throw new IllegalStateException("Cannot retain equipment client result", e); }
        mc.stop();
    }
    private static String hash(Path p) throws Exception { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p))); }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
