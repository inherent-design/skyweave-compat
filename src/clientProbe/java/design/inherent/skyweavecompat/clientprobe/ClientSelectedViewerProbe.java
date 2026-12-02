package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Original EMI transfer and JEI config factory in a disposable integrated world. */
final class ClientSelectedViewerProbe {
    private final Path root;
    private final Minecraft mc;
    private final Consumer<ClientTickEvent.Post> ticker;
    private final Consumer<RenderFrameEvent.Post> renderer;
    private final JsonObject report = new JsonObject();
    private final CompletableFuture<Boolean> preparation;
    private CompletableFuture<JsonObject> observation;
    private InventoryScreen inventory;
    private Screen recipeScreen, configScreen;
    private Object recipe;
    private int phase, frames, ticks;

    private ClientSelectedViewerProbe(Path root, Minecraft mc) {
        this.root = root;
        this.mc = mc;
        ticker = event -> tick();
        renderer = event -> { if (mc.screen != null) frames++; };
        preparation = mc.getSingleplayerServer().submit(() -> {
            var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
            check(player.inventoryMenu.getCarried().isEmpty(), "Fixture cursor is not empty");
            player.getInventory().clearContent();
            player.setGameMode(GameType.SURVIVAL);
            player.getInventory().setItem(0, new ItemStack(Items.OAK_LOG, 3));
            var cargo = new ItemStack(Items.DIAMOND, 7);
            cargo.set(DataComponents.CUSTOM_NAME, Component.literal("Viewer custody"));
            player.getInventory().setItem(8, cargo);
            player.inventoryMenu.broadcastChanges();
            return true;
        });
    }

    static void start(Path root, Minecraft mc) {
        check(Files.isRegularFile(root.resolve("misc-review-fixture.json")) && mc.player != null
                && mc.getSingleplayerServer() != null, "Expected an owned integrated viewer fixture");
        var probe = new ClientSelectedViewerProbe(root, mc);
        NeoForge.EVENT_BUS.addListener(probe.ticker);
        NeoForge.EVENT_BUS.addListener(probe.renderer);
    }

    private static Class<?> type(String name) throws ClassNotFoundException { return Class.forName(name); }

    private void tick() {
        try {
            check(++ticks < 600, "Viewer fixture exceeded tick bound; phase=" + phase + " report=" + report);
            if (mc.player == null || mc.level == null || mc.getOverlay() != null) return;
            var api = type("dev.emi.emi.api.EmiApi");
            var recipeType = type("dev.emi.emi.api.recipe.EmiRecipe");
            if (phase == 0) {
                if (!preparation.isDone()) return;
                check(preparation.join(), "Native setup did not finish");
                if (mc.player.getInventory().getItem(0).getCount() != 3 || mc.gameMode.getPlayerMode() != GameType.SURVIVAL) return;
                var manager = api.getMethod("getRecipeManager").invoke(null);
                recipe = type("dev.emi.emi.api.recipe.EmiRecipeManager").getMethod("getRecipe", ResourceLocation.class)
                        .invoke(manager, ResourceLocation.parse("minecraft:oak_planks"));
                if (recipe == null) return;
                inventory = new InventoryScreen(mc.player);
                mc.setScreen(inventory);
                var stack = type("dev.emi.emi.api.stack.EmiStack").getMethod("of", ItemStack.class)
                        .invoke(null, new ItemStack(Items.OAK_LOG));
                api.getMethod("displayUses", type("dev.emi.emi.api.stack.EmiIngredient")).invoke(null, stack);
                report.addProperty("usageScreen", mc.screen.getClass().getName());
                check(mc.screen != inventory, "Native usage navigation did not open");
                frames = 0; phase = 1;
            } else if (phase == 1 && frames >= 3) {
                api.getMethod("displayRecipe", recipeType).invoke(null, recipe);
                recipeScreen = mc.screen;
                report.addProperty("recipeScreen", recipeScreen.getClass().getName());
                frames = 0; phase = 2;
            } else if (phase == 2 && frames >= 3) {
                var jei = ModList.get().getModContainerById("jei").orElseThrow();
                configScreen = jei.getCustomExtension(net.neoforged.neoforge.client.gui.IConfigScreenFactory.class)
                        .orElseThrow().createScreen(jei, recipeScreen);
                check(configScreen != null && configScreen != recipeScreen, "JEI native config factory returned no screen");
                mc.setScreen(configScreen);
                report.addProperty("configScreen", configScreen.getClass().getName());
                frames = 0; phase = 3;
            } else if (phase == 3 && frames >= 3) {
                report.addProperty("configScrollHandled", configScreen.mouseScrolled(configScreen.width / 2., configScreen.height / 2., 0, -2));
                configScreen.onClose();
                check(mc.screen == recipeScreen, "JEI config did not return to the original recipe owner");
                report.addProperty("sameRecipeOwnerAfterConfig", true);
                frames = 0; phase = 4;
            } else if (phase == 4 && frames >= 3) {
                var kind = type("dev.emi.emi.api.recipe.handler.EmiCraftContext$Type");
                var destination = type("dev.emi.emi.api.recipe.handler.EmiCraftContext$Destination");
                var filler = type("dev.emi.emi.registry.EmiRecipeFiller");
                var handler = filler.getMethod("getFirstValidHandler", recipeType, AbstractContainerScreen.class)
                        .invoke(null, recipe, inventory);
                check(handler != null, "Native inventory recipe handler unavailable");
                report.addProperty("transferHandler", handler.getClass().getName());
                var filled = (boolean) filler.getMethod("performFill", recipeType, AbstractContainerScreen.class, kind, destination, int.class)
                        .invoke(null, recipe, inventory, kind.getField("FILL_BUTTON").get(null), destination.getField("NONE").get(null), 1);
                check(filled, "Original native recipe transfer refused");
                phase = 5;
            } else if (phase >= 5) {
                if (observation == null) {
                    observation = mc.getSingleplayerServer().submit(() -> {
                        var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                        var row = new JsonObject(); int logs = 0, planks = 0, grid = 0;
                        for (var stack : player.getInventory().items) {
                            if (stack.is(Items.OAK_LOG)) logs += stack.getCount();
                            if (stack.is(Items.OAK_PLANKS)) planks += stack.getCount();
                        }
                        for (int i = 1; i <= 4; i++) {
                            var item = player.inventoryMenu.getSlot(i).getItem();
                            check(item.isEmpty() || item.is(Items.OAK_LOG), "Transfer introduced a foreign crafting input");
                            grid += item.getCount();
                        }
                        var cargo = player.getInventory().getItem(8);
                        row.addProperty("logs", logs); row.addProperty("planks", planks); row.addProperty("gridLogs", grid);
                        row.addProperty("cargoExact", cargo.is(Items.DIAMOND) && cargo.getCount() == 7
                                && cargo.getHoverName().getString().equals("Viewer custody"));
                        row.addProperty("cursorEmpty", player.inventoryMenu.getCarried().isEmpty());
                        row.addProperty("result", player.inventoryMenu.getSlot(0).getItem().getCount());
                        return row;
                    });
                    return;
                }
                if (!observation.isDone()) return;
                var row = observation.join(); observation = null;
                report.add("latestServerInventory", row);
                check(row.get("cargoExact").getAsBoolean() && row.get("cursorEmpty").getAsBoolean(), "Transfer changed unrelated custody");
                if (phase == 5) {
                    if (row.get("logs").getAsInt() != 2 || row.get("gridLogs").getAsInt() != 1 || row.get("result").getAsInt() != 4
                            || mc.player.inventoryMenu.getSlot(0).getItem().getCount() != 4) return;
                    report.add("filledServerInventory", row);
                    mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, 0, 0, ClickType.QUICK_MOVE, mc.player);
                    phase = 6;
                } else if (row.get("logs").getAsInt() == 2 && row.get("gridLogs").getAsInt() == 0
                        && row.get("planks").getAsInt() == 4 && row.get("result").getAsInt() == 0) {
                    report.add("craftedServerInventory", row);
                    finish(null);
                }
            }
        } catch (Throwable failure) { finish(failure); }
    }

    private void finish(Throwable failure) {
        NeoForge.EVENT_BUS.unregister(ticker);
        NeoForge.EVENT_BUS.unregister(renderer);
        report.addProperty("passed", failure == null);
        report.addProperty("clientTicks", ticks);
        if (failure != null) report.addProperty("error", failure.toString());
        try { ProbeStateFiles.write(root.resolve("selected-viewer-proof.json"), report.toString()); }
        catch (Exception e) { throw new IllegalStateException("Cannot retain viewer fixture result", e); }
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new IllegalStateException(reason);
    }
}
