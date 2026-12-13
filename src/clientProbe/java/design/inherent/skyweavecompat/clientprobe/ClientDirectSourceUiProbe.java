/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.lang.reflect.Proxy;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Native FTB modal/creative return and registered Ponder consumer, in one owned world. */
final class ClientDirectSourceUiProbe {
    private final Minecraft mc = Minecraft.getInstance();
    private final JsonObject result = new JsonObject();
    private int phase, ticks;
    private Screen inventory;
    private Object quests, modal;

    JsonObject tick() throws Exception {
        if (++ticks < 30) return null;
        ticks = 0;
        switch (phase++) {
            case 0 -> {
                mc.setScreen(new InventoryScreen(mc.player)); inventory = mc.screen;
                require(inventory instanceof CreativeModeInventoryScreen, "Native creative inventory did not open");
                require(mc.player.containerMenu == ((CreativeModeInventoryScreen)inventory).getMenu(), "Initial creative menu owner differs");
                result.addProperty("initialScreen", inventory.getClass().getName());
            }
            case 1 -> {
                quests = Class.forName("dev.ftb.mods.ftbquests.client.ClientQuestFile").getMethod("openGui").invoke(null);
                require(quests != null && mc.screen != inventory, "Native FTB quest screen did not open");
                result.addProperty("questScreen", mc.screen.getClass().getName());
                var panel = Class.forName("dev.ftb.mods.ftblibrary.ui.Panel");
                var consumer = Class.forName("dev.ftb.mods.ftblibrary.util.BooleanConsumer");
                Object callback = Proxy.newProxyInstance(consumer.getClassLoader(), new Class<?>[]{consumer}, (proxy, method, args) -> null);
                modal = Class.forName("dev.ftb.mods.ftblibrary.ui.misc.ConfirmationModal").getConstructor(panel, List.class, consumer)
                        .newInstance(quests, List.of(Component.literal("Dependency qualification")), callback);
                quests.getClass().getMethod("pushModalPanel", Class.forName("dev.ftb.mods.ftblibrary.ui.ModalPanel")).invoke(quests, modal);
            }
            case 2 -> {
                require((Boolean)quests.getClass().getMethod("anyModalPanelOpen").invoke(quests), "Native modal absent");
                quests.getClass().getMethod("closeModalPanel", Class.forName("dev.ftb.mods.ftblibrary.ui.ModalPanel")).invoke(quests, modal);
                require(!(Boolean)quests.getClass().getMethod("anyModalPanelOpen").invoke(quests), "Native modal did not close");
                require(mc.screen != inventory, "Closing modal incorrectly left quest screen"); result.addProperty("modalCloseRetainsQuestOwner", true);
                quests.getClass().getMethod("closeGui", boolean.class).invoke(quests, true);
            }
            case 3 -> {
                require(mc.screen == inventory, "FTB did not return original creative screen");
                require(mc.player.containerMenu == ((CreativeModeInventoryScreen)inventory).getMenu(), "FTB restored screen without its creative menu");
                result.addProperty("creativeScreenAndMenuRestored", true);
                mc.screen.onClose();
                var item = ResourceLocation.parse("linearbearing:linear_bearing");
                var scenes = net.createmod.ponder.foundation.PonderIndex.getSceneAccess().compile(item);
                require(scenes.size() == 3, "Expected three native registered Linear scenes, got " + scenes.size());
                var rows = new JsonArray();
                for (var scene : scenes) {
                    scene.begin(); scene.seekToTime(scene.getTotalTime());
                    var row = new JsonObject(); row.addProperty("id", scene.getId().toString()); row.addProperty("title", scene.getTitle());
                    row.addProperty("ticks", scene.getTotalTime()); require(!scene.getTitle().contains(".ponder."), "Untranslated Ponder title"); rows.add(row);
                }
                result.add("scenes", rows);
                mc.setScreen(net.createmod.ponder.foundation.ui.PonderUI.of(item));
            }
            case 4 -> {
                require(mc.screen instanceof net.createmod.ponder.foundation.ui.PonderUI, "Original Ponder UI missing");
                result.addProperty("ponderScreen", mc.screen.getClass().getName());
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, "direct-source-ponder.png", mc.getMainRenderTarget(), ignored -> {});
                mc.screen.onClose();
            }
            default -> {
                require(!(mc.screen instanceof net.createmod.ponder.foundation.ui.PonderUI), "Ponder did not close");
                result.addProperty("glError", org.lwjgl.opengl.GL11C.glGetError()); require(result.get("glError").getAsInt() == 0, "UI GL error");
                result.addProperty("passed", true);
                result.addProperty("scope", "Actual FTB quest/modal/creative menu return and Ponder compiled scenes/UI/close in one current-cohort integrated world; no hardware, TCP, reward editor, or all-scene acceptance.");
                return result;
            }
        }
        ProbeStateFiles.write(net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve("direct-source-ui-progress.json"), result.toString());
        return null;
    }
    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
