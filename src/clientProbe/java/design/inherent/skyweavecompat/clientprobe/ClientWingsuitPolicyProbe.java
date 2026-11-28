/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.diggydwarff.parachutist.Parachutist;
import com.diggydwarff.parachutist.WingsuitRig;
import com.google.gson.*;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import java.nio.file.*;
import java.security.MessageDigest;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.controls.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/** Native registration/tooltip/control-screen observation; no player or gameplay acceptance. */
final class ClientWingsuitPolicyProbe {
    private final Minecraft mc = Minecraft.getInstance();
    private final Path root = FMLPaths.GAMEDIR.get();
    private final JsonObject report = new JsonObject();
    private final JsonObject marker;
    private int ticks, frames, controlDraws, openedFrame = -1, shotFrame = -1;
    private boolean focused, opened, stopped;
    private volatile boolean screenshotDone;
    private String screenshotStatus;

    ClientWingsuitPolicyProbe() {
        try {
            marker = JsonParser.parseString(Files.readString(root.resolve("wingsuit-client-fixture.json"))).getAsJsonObject();
            check(marker.get("owner").getAsString().equals("skyweave-wingsuit-session") && marker.get("clientPolicy").getAsBoolean(), "Wrong UI fixture marker");
            check(marker.get("wingsuitOnly").getAsBoolean() == OptionalIntegrations.enabled(Feature.PARACHUTIST_WINGSUIT_ONLY), "Actual wingsuit-only selection differs");
            if (marker.has("drinkRemoval")) check(marker.get("drinkRemoval").getAsBoolean()
                    == OptionalIntegrations.enabled(Feature.PARACHUTIST_RED_BULL), "Actual drink policy selection differs");
            var artifact = ModList.get().getModFileById("skyweave_compat").getFile().getFilePath();
            check(hash(artifact).equals(marker.get("productSha256").getAsString()), "Loaded UI product differs");
            check(hash(ModList.get().getModFileById("parachutist").getFile().getFilePath()).equals(marker.get("providerSha256").getAsString()), "Loaded UI provider differs");
            check(!ModList.get().isLoaded("dynamic_fps"), "This explicit UI minimum cohort requires Dynamic FPS absence");
        } catch (Exception e) { throw new IllegalStateException("Refusing unmarked native policy UI", e); }
        report.add("marker", marker);
        report.addProperty("scope", "Native client option registrations, original item tooltip values and rendered native keybind screen; no gameplay/held tooltip/from-Use acceptance");
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Post event) -> frames++);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ScreenEvent.Render.Post event) -> {
            if (opened && event.getScreen() == mc.screen && mc.screen instanceof KeyBindsScreen
                    && mc.getOverlay() == null) controlDraws++;
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
    }

    private void tick() {
        if (stopped) return;
        try {
            check(++ticks <= 1200, "Native UI fixture tick bound exceeded");
            if (!opened && mc.screen instanceof TitleScreen && frames > 4) {
                Path ready = root.resolve("wingsuit-title-ready.json");
                if (!Files.isRegularFile(ready)) {
                    var value = new JsonObject(); value.addProperty("pid", ProcessHandle.current().pid()); value.addProperty("root", root.toString());
                    value.addProperty("windowFocused", mc.isWindowActive()); Files.writeString(ready, value.toString());
                }
                Path admission = root.resolve("wingsuit-initial-focus.json");
                if (!Files.isRegularFile(admission)) return;
                check(Files.size(admission) < 2048, "UI focus admission bound exceeded");
                var value = JsonParser.parseString(Files.readString(admission)).getAsJsonObject();
                check(value.get("pid").getAsLong() == ProcessHandle.current().pid()
                        && Path.of(value.get("root").getAsString()).toRealPath().equals(root.toRealPath()), "Wrong UI focus admission");
                if (!focused) { GLFW.glfwFocusWindow(mc.getWindow().getWindow()); focused = true; return; }
                if (!mc.isWindowActive()) return;
                observe(); opened = true;
                var screen = new KeyBindsScreen(new TitleScreen(), mc.options); mc.setScreen(screen);
                var field = KeyBindsScreen.class.getDeclaredField("keyBindsList"); field.setAccessible(true);
                var list = (KeyBindsList)field.get(screen);
                var rows = new JsonArray(); int first = -1;
                for (int i = 0; i < list.children().size(); i++) {
                    var entry = list.children().get(i);
                    if (!(entry instanceof KeyBindsList.KeyEntry)) continue;
                    var key = entry.getClass().getDeclaredField("key"); key.setAccessible(true);
                    var mapping = (KeyMapping)key.get(entry);
                    if (!mapping.getName().startsWith("key.parachutist.")) continue;
                    if (first < 0) first = i;
                    rows.add(mapping.getName());
                }
                check(first >= 0, "Native Parachutist key category missing");
                list.setScrollAmount(Math.max(0, (first - 1) * 20));
                report.add("nativeControlRows", rows); report.addProperty("screen", screen.getClass().getName());
                openedFrame = frames; return;
            }
            if (!opened) return;
            check(mc.isWindowActive(), "UI fixture lost focus");
            if (shotFrame < 0 && frames >= openedFrame + 5 && controlDraws >= 5 && mc.getOverlay() == null
                    && mc.screen instanceof KeyBindsScreen) {
                shotFrame = frames;
                Screenshot.grab(root.toFile(), "wingsuit-keybindings.png", mc.getMainRenderTarget(), message -> {
                    screenshotStatus = message.getContents() instanceof TranslatableContents t ? t.getKey() : message.getString();
                    screenshotDone = true;
                });
            }
            if (screenshotDone && frames > shotFrame + 2) {
                check("screenshot.success".equals(screenshotStatus) && Files.isRegularFile(root.resolve("screenshots/wingsuit-keybindings.png")), "Native UI screenshot failed");
                report.addProperty("screenshotSha256", hash(root.resolve("screenshots/wingsuit-keybindings.png")));
                check(mc.getOverlay() == null && mc.screen instanceof KeyBindsScreen, "Native control screen was covered or replaced");
                report.addProperty("nativeControlDraws", controlDraws);
                report.addProperty("frames", frames); report.addProperty("explicitInitialFixtureFocus", true);
                report.addProperty("windowFocused", GLFW.glfwGetWindowAttrib(mc.getWindow().getWindow(), GLFW.GLFW_FOCUSED));
                report.addProperty("passed", true); stop();
            }
        } catch (Throwable failure) { failure.printStackTrace(); report.addProperty("error", failure.toString()); report.addProperty("passed", false); stop(); }
    }

    private void observe() throws Exception {
        if (marker.has("policyDataInputs") && !marker.getAsJsonObject("policyDataInputs").isEmpty()) {
            check(net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.CLIENT,
                    "Data-side control did not run on the physical client");
            for (var entry : marker.getAsJsonObject("policyDataInputs").entrySet()) {
                check(java.util.Set.of("parachutist-wingsuit-only.zip", "parachutist-red-bull-removal.zip").contains(entry.getKey()),
                        "Unexpected policy data input");
                check(hash(root.resolve("config/skyweave/data-packs").resolve(entry.getKey())).equals(entry.getValue().getAsString()),
                        "Staged client data input differs");
            }
            var available = new JsonArray(); var selected = new JsonArray();
            for (String id : mc.getResourcePackRepository().getAvailableIds()) {
                check(!id.startsWith("skyweave_compat/parachutist-"), "Server-data policy exposed as a client resource pack");
                available.add(id);
            }
            for (String id : mc.getResourcePackRepository().getSelectedIds()) selected.add(id);
            report.add("nativeClientResourcePacksAvailable", available);
            report.add("nativeClientResourcePacksSelected", selected);
            report.addProperty("policyDataRemainsServerOnly", true);
        }
        var keys = new JsonArray(); var otherKeys = new JsonArray(); int toggles = 0, rolls = 0;
        for (var key : mc.options.keyMappings) if (!key.getName().startsWith("key.parachutist.")) {
            var row = new JsonObject(); row.addProperty("name", key.getName()); row.addProperty("key", key.getKey().getValue());
            row.addProperty("defaultKey", key.getDefaultKey().getValue()); row.addProperty("modifier", key.getKeyModifier().name());
            otherKeys.add(row);
        }
        report.add("otherBindings", otherKeys);
        report.addProperty("inventoryKey", mc.options.keyInventory.getKey().getValue());
        report.addProperty("inventoryDefaultKey", mc.options.keyInventory.getDefaultKey().getValue());
        if (marker.has("inventoryKeyFixture") && marker.get("inventoryKeyFixture").getAsBoolean())
            check(mc.options.keyInventory.getKey().getValue() == GLFW.GLFW_KEY_H && mc.options.keyInventory.getDefaultKey().getValue() == GLFW.GLFW_KEY_E,
                    "Unrelated custom inventory binding changed");
        for (var key : mc.options.keyMappings) if (key.getName().startsWith("key.parachutist.")) {
            var row = new JsonObject(); row.addProperty("name", key.getName()); row.addProperty("key", key.getKey().getValue());
            row.addProperty("defaultKey", key.getDefaultKey().getValue()); keys.add(row);
            if (key.getName().equals("key.parachutist.toggle")) toggles++;
            else if (key.getName().equals("key.parachutist.roll_left") || key.getName().equals("key.parachutist.roll_right")) rolls++;
        }
        var field = com.diggydwarff.parachutist.client.ParachutistClient.class.getDeclaredField("TOGGLE"); field.setAccessible(true);
        var nativeToggle = (KeyMapping)field.get(null);
        report.add("registeredKeys", keys); report.addProperty("toggleRows", toggles); report.addProperty("rollRows", rolls);
        report.addProperty("nativeToggleUnbound", nativeToggle.isUnbound());
        var variants = new JsonArray();
        for (var item : BuiltInRegistries.ITEM) if (item instanceof com.diggydwarff.parachutist.WingsuitItem) {
            var stack = item.getDefaultInstance(); var copy = stack.copy(); var rows = tooltip(stack);
            check(ItemStack.matches(stack, copy), "Variant tooltip modified components");
            if (marker.get("expectRetiredPresentation").getAsBoolean())
                check(!has(rows, "tooltip.parachutist.wingsuit_chute") && !has(rows, "tooltip.parachutist.rig_attach"), "Variant retains canopy instruction");
            var row = new JsonObject(); row.addProperty("item", BuiltInRegistries.ITEM.getKey(item).toString()); row.add("tooltip", rows); variants.add(row);
        }
        check(variants.size() == 17, "Native wing variant roster differs"); report.add("variantTooltips", variants);
        var suit = Parachutist.WINGSUIT.get().getDefaultInstance();
        report.add("plainTooltip", tooltip(suit));
        suit.setDamageValue(37); suit.set(DataComponents.CUSTOM_NAME, Component.literal("Retained suit"));
        var canopy = Parachutist.PARACHUTE.get().getDefaultInstance(); canopy.set(DataComponents.CUSTOM_NAME, Component.literal("Retained canopy"));
        suit.set(WingsuitRig.ATTACHED.get(), ItemContainerContents.fromItems(java.util.List.of(canopy)));
        var before = suit.copy(); report.add("savedRigTooltip", tooltip(suit));
        check(ItemStack.matches(before, suit), "Tooltip modified saved components");
        report.addProperty("savedComponentsUnchanged", true);
        String icon = BuiltInRegistries.ITEM.getKey(Parachutist.TAB.get().getIconItem().getItem()).toString();
        report.addProperty("creativeIcon", icon);
        boolean retired = toggles == 0 && rolls == 2 && nativeToggle.isUnbound() && icon.equals("parachutist:wingsuit")
                && !has(report.getAsJsonArray("plainTooltip"), "tooltip.parachutist.wingsuit_chute")
                && !has(report.getAsJsonArray("plainTooltip"), "tooltip.parachutist.rig_attach");
        report.addProperty("retiredPresentationSatisfied", retired);
        if (marker.get("expectRetiredPresentation").getAsBoolean()) check(retired, "Requested retirement presentation is incomplete");
        if (!marker.get("wingsuitOnly").getAsBoolean()) check(toggles == 1 && rolls == 2 && !nativeToggle.isUnbound()
                && icon.equals("parachutist:parachute"), "Native OFF presentation differs");
    }

    private static JsonArray tooltip(ItemStack stack) {
        var out = new JsonArray();
        for (var line : stack.getTooltipLines(Item.TooltipContext.EMPTY, null, TooltipFlag.NORMAL)) {
            var row = new JsonObject(); row.addProperty("text", line.getString());
            if (line.getContents() instanceof TranslatableContents t) row.addProperty("key", t.getKey());
            out.add(row);
        }
        return out;
    }
    private static boolean has(JsonArray rows, String key) {
        for (var value : rows) { var row = value.getAsJsonObject(); if (row.has("key") && row.get("key").getAsString().equals(key)) return true; }
        return false;
    }
    private void stop() {
        stopped = true;
        try { Files.writeString(root.resolve("wingsuit-client-result.json"), report.toString()); }
        catch (Exception e) { throw new IllegalStateException(e); }
        mc.stop();
    }
    private static String hash(Path path) throws Exception { return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))); }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
