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
    private static final List<String> USE_MODES = List.of("main-body", "main-pass-off-potion", "off-body-swap", "retired-main-off-potion", "main-potion-off-wing", "retired-drink-off-potion", "cancelled-pass-wing", "cancelled-fail-wing");
    private static final List<String> MENU_MODES = List.of("menu-body-equip", "menu-body-retrieve", "menu-chest-refusal", "menu-back-refusal", "menu-legacy-recovery", "menu-body-swap");
    private final List<String> MODES;
    private final boolean menu;
    private int menuSent = -1, menuWait;
    private boolean menuOpened, menuCapturePending, menuInitialCaptured, menuFinalCaptured;
    private boolean menuDiagnosticCaptured;
    private final JsonArray menuJournal = new JsonArray();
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
            menu = marker.has("equipmentMenu") && marker.get("equipmentMenu").getAsBoolean();
            MODES = menu ? MENU_MODES : USE_MODES;
            check(marker.get("equipmentCaseCount").getAsInt() == MODES.size(), "Declared client equipment case roster differs");
            check(root.toRealPath().equals(Path.of(System.getProperty("neighbors.probe.wingsuitRoot")).toRealPath()), "Equipment shared root differs");
            check(mc.getUser().getName().equals("E0WingProbe"), "Unexpected equipment profile");
            for (var p : Map.of("skyweave_compat", "productSha256", "parachutist", "providerSha256").entrySet())
                check(hash(ModList.get().getModFileById(p.getKey()).getFile().getFilePath()).equals(marker.get(p.getValue()).getAsString()), "Loaded equipment archive differs: " + p.getKey());
            check(marker.get("wingsuitOnly").getAsBoolean() == design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.PARACHUTIST_EQUIPMENT), "Client equipment policy differs");
            if (ModList.get().isLoaded("dynamic_fps")) {
                var config = Class.forName("dynamic_fps.impl.config.DynamicFPSConfig");
                Object instance = config.getField("INSTANCE").get(null);
                check(!(Boolean)config.getMethod("enabled").invoke(instance), "Dynamic FPS is enabled");
                check((Boolean)Class.forName("dynamic_fps.impl.DynamicFPSMod").getMethod("isDisabled").invoke(null), "Dynamic FPS effective suppression remains active");
                report.addProperty("dynamicFps", "installed and natively disabled");
            } else report.addProperty("dynamicFps", "absent in explicit minimum cohort");
            var loadedMods = new JsonObject();
            ModList.get().getMods().forEach(mod -> loadedMods.addProperty(mod.getModId(), mod.getVersion().toString()));
            report.add("loadedMods", loadedMods);
            var enabled = Class.forName("io.wispforest.owo.network.OwoHandshake").getDeclaredField("ENABLED"); enabled.setAccessible(true);
            check(enabled.getBoolean(null), "Native library handshake must stay enabled");
            report.addProperty("owoHandshakeEnabled", true);
            onPress = MouseHandler.class.getDeclaredMethod("onPress", long.class, int.class, int.class, int.class); onPress.setAccessible(true);
        } catch (Exception e) { throw new IllegalStateException("Refusing unmarked equipment client", e); }
        report.add("menuJournal", menuJournal);
        report.add("marker", marker); report.add("cases", cases); report.add("inputs", inputs); report.add("nativeUseCalls", nativeCalls); report.add("nativeRightClickEvents", nativeEvents); active = this;
        report.addProperty("scope", menu ? "Original Accessories screen mouse-click/release callbacks and native open/click packets; actual slot geometry and full component replication, with explicit original variant and unchanged preferences. Not OS hardware input, other screen variants, flight, disk or full playing cohort."
                : "Original native MouseHandler right-click and keyboard Sneak callbacks, native hand loop/prediction/packets, and replicated full item components; no direct client game-mode Use/equip, equipment GUI, flight or disk proof.");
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
            if (mc.player == null || mc.level == null || frames < 3 || mc.screen != null && !(menu && mc.screen instanceof io.wispforest.accessories.client.gui.AccessoriesScreen)) return;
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
                if (menu && !menuFinalCaptured) { menuFinalCaptured = true; captureMenu("after"); return; }
                if (menuCapturePending) return;
                var row = new JsonObject(); row.addProperty("mode", MODES.get(completed)); row.add("clientAfter", gear()); row.addProperty("worldFrames", frames); row.addProperty("clientUsingItem", mc.player.isUsingItem());
                row.addProperty("nativeUseReleased", !mc.options.keyUse.isDown()); check(!mc.options.keyUse.isDown(), "Native mouse release did not reach Use mapping"); cases.add(row);
                completed = count; requested = false; menuSent = -1; menuWait = 0; menuOpened = false; menuInitialCaptured = menuFinalCaptured = false;
                if (menu && mc.screen != null) { mc.player.closeContainer(); return; }
            }
            if ((phase.equals("ready") || phase.equals("case-complete")) && !requested) {
                if (completed == MODES.size()) { send("finish", "none"); requested = true; return; }
                send("start", MODES.get(completed)); requested = true; crouchSent = inputSent = false; caseTicks = 0; return;
            }
            if (phase.equals("armed") && menu) { menuTick(state); return; }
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
                check(completed == MODES.size() && cases.size() == MODES.size() && (menu ? menuJournal.size() == 15 : inputs.size() == MODES.size()) && frames > 20, "Incomplete equipment input/render progression");
                if (menu) check(report.get("nativeScreenPreference").getAsString().equals(io.wispforest.accessories.Accessories.config().screenOptions.selectedScreenType().name()), "Native screen preference changed");
                report.addProperty("passed", true); stop();
            }
        } catch (Throwable failure) { failure.printStackTrace(); report.addProperty("passed", false); report.addProperty("error", failure.toString()); stop(); }
    }

    private void menuTick(JsonObject state) throws Exception {
        var owner = new JsonObject();
        owner.addProperty("screen", mc.screen == null ? "game" : mc.screen.getClass().getName());
        owner.addProperty("screenTitle", mc.screen == null ? "" : mc.screen.getTitle().getString());
        owner.addProperty("container", mc.player.containerMenu.getClass().getName());
        owner.addProperty("containerId", mc.player.containerMenu.containerId);
        owner.addProperty("openRequestSent", menuOpened);
        owner.addProperty("caseTicks", caseTicks);
        report.add("nativeMenuOwner", owner);
        if (menuOpened && !menuDiagnosticCaptured && caseTicks >= 8) {
            menuDiagnosticCaptured = true;
            net.minecraft.client.Screenshot.grab(root.toFile(), "equipment-requested-screen.png", mc.getMainRenderTarget(),
                    message -> mc.execute(() -> {
                        report.addProperty("nativeRequestedScreenCapture", "screenshots/equipment-requested-screen.png");
                        report.addProperty("nativeRequestedScreenCaptureSaved", Files.isRegularFile(root.resolve("screenshots/equipment-requested-screen.png")));
                        report.addProperty("nativeRequestedScreenCaptureMessage", message.getString());
                    }));
        }
        check(++caseTicks < 420, "Native equipment screen deadline exceeded");
        if (!menuOpened) {
            if (!gear().equals(state.getAsJsonObject("before"))) return;
            check(mc.screen == null, "Unexpected screen before native menu open");
            String preference = io.wispforest.accessories.Accessories.config().screenOptions.selectedScreenType().name();
            if (report.has("nativeScreenPreference")) check(report.get("nativeScreenPreference").getAsString().equals(preference), "Native screen preference changed between cases");
            else report.addProperty("nativeScreenPreference", preference);
            // Explicit original menu variant through its native packet; never change the user's screen preference.
            io.wispforest.accessories.networking.AccessoriesNetworking.sendToServer(
                    io.wispforest.accessories.networking.server.ScreenOpen.of(false, io.wispforest.accessories.menu.AccessoriesMenuVariant.ORIGINAL));
            menuOpened = true; menuWait = 0; return;
        }
        if (!(mc.screen instanceof io.wispforest.accessories.client.gui.AccessoriesScreen screen)) return;
        report.addProperty("nativeMenuCapturePending", menuCapturePending);
        report.addProperty("nativeMenuWait", menuWait);
        if (menuCapturePending || ++menuWait < 8) return;
        if (!menuInitialCaptured) { menuInitialCaptured = true; captureMenu("before"); return; }
        var nativeMenu = screen.getMenu();
        int step = state.get("menuStep").getAsInt();
        report.addProperty("nativeMenuSentStep", menuSent);
        report.addProperty("nativeMenuServerStep", step);
        var actualGear = gear();
        var expectedGear = state.getAsJsonObject("gear");
        report.addProperty("nativeMenuGearSynchronized", actualGear.equals(expectedGear));
        if (!report.has("firstNativeMenuGearMismatch") && !actualGear.equals(expectedGear)) {
            var mismatch = new JsonObject();
            mismatch.add("client", actualGear);
            mismatch.add("server", expectedGear.deepCopy());
            report.add("firstNativeMenuGearMismatch", mismatch);
        }
        if (menuSent == step || !actualGear.equals(expectedGear)) return;
        String mode = MODES.get(completed);
        var actions = switch (mode) {
            case "menu-body-equip" -> List.of("inventory9", "body");
            case "menu-body-retrieve" -> List.of("body", "inventory9");
            case "menu-chest-refusal" -> List.of("inventory9", "chest", "inventory9");
            case "menu-back-refusal" -> List.of("inventory9", "back", "inventory9");
            case "menu-legacy-recovery" -> List.of("chest", "inventory9");
            case "menu-body-swap" -> List.of("inventory9", "body", "inventory9");
            default -> throw new AssertionError("Unknown original menu case");
        };
        check(step < actions.size(), "Native menu step out of bounds");
        var roster = new JsonArray();
        net.minecraft.world.inventory.Slot selected = null;
        for (var slot : nativeMenu.slots) {
            String target = slot instanceof io.wispforest.accessories.menu.AccessoriesInternalSlot accessory && !accessory.isCosmetic ? io.wispforest.accessories_compat.curios.wrapper.CuriosConversionUtils.slotConvertToC(accessory.slotName())
                    : slot.container == mc.player.getInventory() && slot.getContainerSlot() == 9 ? "inventory9"
                    : slot.container == mc.player.getInventory() && slot.getContainerSlot() == 38 ? "chest" : "other";
            var row = new JsonObject(); row.addProperty("index", slot.index); row.addProperty("target", target); row.addProperty("active", slot.isActive());
            row.addProperty("x", slot.x); row.addProperty("y", slot.y);
            if (slot instanceof io.wispforest.accessories.menu.AccessoriesInternalSlot accessory) row.addProperty("nativeSlotName", accessory.slotName());
            roster.add(row);
            if (target.equals(actions.get(step))) { check(selected == null, "Ambiguous native menu target"); selected = slot; }
        }
        report.add("lastNativeSlotRoster", roster);
        check(selected != null && selected.isActive(), "Original menu target is unavailable: " + actions.get(step));
        double x = screen.leftPos() + selected.x + 8, y = screen.topPos() + selected.y + 8;
        check(x >= 0 && x < screen.width && y >= 0 && y < screen.height, "Menu target is outside actual screen");
        var row = new JsonObject(); row.addProperty("mode", mode); row.addProperty("step", step); row.addProperty("target", actions.get(step));
        row.addProperty("slotIndex", selected.index); row.addProperty("containerId", nativeMenu.containerId);
        row.addProperty("x", x); row.addProperty("y", y); row.addProperty("worldFrames", frames); row.add("before", gear());
        check(screen.mouseClicked(x, y, 0), "Original menu did not handle native click"); screen.mouseReleased(x, y, 0);
        row.add("clientPredicted", gear()); menuJournal.add(row); menuSent = step; menuWait = 0;
        var command = new JsonObject(); command.addProperty("sequence", ++sequence); command.addProperty("operation", "menu-step");
        command.addProperty("case", mode); command.addProperty("step", step);
        Files.writeString(root.resolve("wingsuit-command.pending"), command.toString());
        Files.move(root.resolve("wingsuit-command.pending"), root.resolve("wingsuit-command.json"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
    private void captureMenu(String stage) {
        String name = MODES.get(completed) + "-" + stage + ".png";
        check(!Files.exists(root.resolve("screenshots").resolve(name)), "Preserve original equipment capture");
        menuCapturePending = true;
        net.minecraft.client.Screenshot.grab(root.toFile(), name, mc.getMainRenderTarget(), message -> mc.execute(() -> {
            if (!Files.isRegularFile(root.resolve("screenshots").resolve(name))) {
                report.addProperty("error", "Equipment capture failed: " + message.getString()); report.addProperty("passed", false); stop(); return;
            }
            menuCapturePending = false;
        }));
    }

    private JsonObject gear() {
        var p = mc.player; var inv = CuriosApi.getCuriosInventory(p).orElseThrow(); var out = new JsonObject();
        out.add("body", stack(inv.getStacksHandler("body").orElseThrow().getStacks().getStackInSlot(0)));
        out.add("back", stack(inv.getStacksHandler("back").orElseThrow().getStacks().getStackInSlot(0)));
        out.add("chest", stack(p.getItemBySlot(EquipmentSlot.CHEST))); out.add("main", stack(p.getMainHandItem())); out.add("off", stack(p.getOffhandItem()));
        var other = new JsonArray(); for (int i = 0; i < p.getInventory().items.size(); i++) if (i != p.getInventory().selected) other.add(stack(p.getInventory().getItem(i)));
        out.add("otherInventory", other); out.add("cursor", stack(p.containerMenu.getCarried())); return out;
    }
    private JsonElement stack(ItemStack value) { return ItemStack.OPTIONAL_CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, mc.player.registryAccess()), value).getOrThrow(); }
    public static void nativeUse(net.minecraft.world.entity.player.Player actor, net.minecraft.world.InteractionHand hand,
            net.minecraft.world.InteractionResult result, boolean after) {
        var self = active;
        if (self == null || self.stopped || actor != self.mc.player || !self.mc.isSameThread()) return;
        check(self.nativeCalls.size() < 64, "Client native Use diagnostic bound exceeded");
        var row = new JsonObject(); row.addProperty("mode", self.completed < self.MODES.size() ? self.MODES.get(self.completed) : "complete");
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
