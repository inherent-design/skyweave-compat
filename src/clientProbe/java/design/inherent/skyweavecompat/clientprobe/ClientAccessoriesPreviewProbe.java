package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import io.wispforest.accessories.api.AccessoriesCapability;
import io.wispforest.accessories.menu.AccessoriesMenuVariant;
import io.wispforest.accessories.networking.AccessoriesNetworking;
import io.wispforest.accessories.networking.server.ScreenOpen;
import java.nio.file.Files;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Arranged real menus/equipment/renderers in an owned integrated world; no physical input claim. */
public final class ClientAccessoriesPreviewProbe {
    public static long vertices;
    private static final JsonArray errors = new JsonArray();
    private static final java.util.Set<String> errorKeys = new java.util.HashSet<>();
    private static int errorCount;
    public static void error(ItemStack stack, Throwable cause) {
        errorCount++;
        if (!errorKeys.add(BuiltInRegistries.ITEM.getKey(stack.getItem()) + ":" + cause)) return;
        var row = new JsonObject(); row.addProperty("item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        row.addProperty("cause", cause.toString()); errors.add(row);
    }
    private final Minecraft mc = Minecraft.getInstance();
    private final JsonArray rows = new JsonArray();
    private final boolean enabled = Boolean.getBoolean("skyweave_compat.probe.accessoriesExpected");
    private int ticks, stage, entered, variant;
    private long before;
    private boolean opened, finished;
    private String equipped;
    public ClientAccessoriesPreviewProbe() { NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick()); }
    private void tick() {
        if (finished) return;
        try {
            if (++ticks > 1600) throw new IllegalStateException("Preview timeout stage " + stage);
            if (!opened && mc.getOverlay() == null && mc.screen instanceof TitleScreen) {
                opened = true;
                mc.createWorldOpenFlows().createFreshLevel("accessories-preview-owned",
                        new LevelSettings("Accessories preview", GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                        new WorldOptions(42, false, false), regs -> regs.registryOrThrow(Registries.WORLD_PRESET)
                                .get(ResourceLocation.withDefaultNamespace("flat")).createWorldDimensions(), mc.screen);
                return;
            }
            if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) return;
            switch (stage) {
                case 0 -> {
                    check(design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.ACCESSORIES_SODIUM_PREVIEW) == enabled, "Selection mismatch");
                    equipped = mc.getSingleplayerServer().submit(() -> {
                        var p = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                        var cap = AccessoriesCapability.get(p); check(cap != null, "Server capability absent");
                        for (String id : new String[]{"travelersbackpack:snow", "minecraft:lantern"}) {
                            var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
                            check(item != net.minecraft.world.item.Items.AIR, "Missing item " + id);
                            check(cap.attemptToEquipAccessory(new ItemStack(item)) != null, "Could not equip " + id + "; slots=" + cap.getContainers().keySet());
                        }
                        p.containerMenu.broadcastChanges(); return snapshot(cap);
                    }).join(); next();
                }
                case 1 -> { if (ticks - entered > 30) {
                    check(snapshot(AccessoriesCapability.get(mc.player)).equals(equipped), "Equipment not synchronized");
                    before = vertices; AccessoriesNetworking.sendToServer(ScreenOpen.of(false, AccessoriesMenuVariant.values()[variant])); next();
                }}
                case 2 -> { if (mc.screen != null && mc.screen.getClass().getName().contains(variant == 0 ? ".AccessoriesScreen" : ".AccessoriesExperimentalScreen") && ticks - entered > 35) {
                    check(!enabled || vertices > before, "No native preview vertex deliveries");
                    check(!enabled || errors.isEmpty(), "Repaired preview logged renderer failure: " + errors);
                    check(snapshot(AccessoriesCapability.get(mc.player)).equals(equipped), "Client equipment changed in preview");
                    screenshot("preview-" + variant);
                    var row = new JsonObject(); row.addProperty("screen", mc.screen.getClass().getName()); row.addProperty("vertices", vertices - before); rows.add(row);
                    mc.screen.onClose(); next();
                }}
                case 3 -> { if (ticks - entered > 8) {
                    check(mc.player.containerMenu == mc.player.inventoryMenu, "Native menu did not close");
                    mc.setScreen(new InventoryScreen(mc.player)); next();
                }}
                case 4 -> { if (ticks - entered > 12) {
                    check(mc.screen instanceof InventoryScreen, "Inventory recovery failed"); screenshot("inventory-" + variant);
                    mc.screen.onClose();
                    String actual = mc.getSingleplayerServer().submit(() -> snapshot(AccessoriesCapability.get(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID())))).join();
                    check(actual.equals(equipped), "Server equipment changed after closing");
                    if (++variant < 2) { stage = 1; entered = ticks; } else {
                        check(enabled || errors.toString().contains("AbstractMethodError"), "OFF control did not reproduce interface error");
                        check(enabled || errors.toString().contains("travelersbackpack:snow"), "Backpack negative not exercised");
                        check(enabled || errors.toString().contains("minecraft:lantern"), "Lantern negative not exercised");
                        finish(null);
                    }
                }}
            }
        } catch (Throwable error) { error.printStackTrace(); finish(error); }
    }
    private static String snapshot(AccessoriesCapability cap) {
        check(cap != null, "Missing capability"); var rows = new java.util.TreeMap<String, String>();
        cap.getContainers().forEach((name, c) -> { for (int i = 0; i < c.getSize(); i++) { var s = c.getAccessories().getItem(i); if (!s.isEmpty()) rows.put(name + ":" + i, s.toString()); }});
        return rows.toString();
    }
    private void screenshot(String name) {
        try (var image = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            image.writeToFile(FMLPaths.GAMEDIR.get().resolve(name + ".png"));
        } catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
    }
    private void next() { stage++; entered = ticks; }
    private void finish(Throwable failure) {
        if (finished) return; finished = true; var report = new JsonObject(); report.addProperty("passed", failure == null);
        report.addProperty("enabled", enabled); report.addProperty("stage", stage); report.addProperty("vertices", vertices);
        report.addProperty("errorCount", errorCount);
        report.add("errors", errors); report.add("cases", rows); report.addProperty("equipped", equipped);
        report.addProperty("scope", "Real native Accessories menus and item renderers in an arranged integrated world; no physical input, whole-pack or item-transfer acceptance");
        if (failure != null) report.addProperty("error", failure.toString());
        try { Files.writeString(FMLPaths.GAMEDIR.get().resolve("accessories-preview-proof.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report)); }
        catch (Exception e) { throw new IllegalStateException(e); }
        mc.stop();
    }
    private static void check(boolean value, String message) { if (!value) throw new IllegalStateException(message); }
}
