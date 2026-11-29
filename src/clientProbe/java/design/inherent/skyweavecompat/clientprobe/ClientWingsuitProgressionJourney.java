/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Actual synced quest display, with a separate opt-in native acquisition journey. */
final class ClientWingsuitProgressionJourney {
    private final Minecraft mc = Minecraft.getInstance();
    private final Path root;
    private final JsonObject report;
    private final ClientWingsuitAcquisitionJourney acquisition;
    private CompletableFuture<JsonObject> serverResult;
    private net.minecraft.client.gui.screens.Screen book;
    private int draws;
    private boolean captured;
    private volatile boolean captureDone;

    ClientWingsuitProgressionJourney(Path root, JsonObject report, boolean acquire, boolean reopen) {
        this.root = root; this.report = report;
        check(!reopen || acquire,"Saved acquisition requires its native acquisition observer");
        acquisition = acquire ? new ClientWingsuitAcquisitionJourney(root, report, reopen) : null;
        report.addProperty("progressionScope", acquire ? "Native survival crafting and FTB reward control; actual original progress changes, no direct output/progress/reward grants" : "Actual connected ClientQuestFile task and native display-cache choices on the client thread, original quest-book draw, separate original server recipe/predicate kernels. No menu crafting, ingredient debit, quest acquisition/reward claim or saved migration acceptance.");
        if(reopen)report.addProperty("progressionScope","Native copied saved acquisition reopen; no new crafting or setup grants");
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Render.Post e) -> {
            if (book != null && e.getScreen() == book && mc.getOverlay() == null) draws++;
        });
    }

    boolean tick() throws Exception {
        if (acquisition != null) return acquisition.tick();
        check(mc.isSameThread(), "Quest display left the client owner");
        if (serverResult == null) {
            if (mc.screen != null || ClientQuestFile.INSTANCE == null
                    || !(ClientQuestFile.INSTANCE.getTask(0x38ED03F29127A33FL) instanceof ItemTask)) return false;
            var server = mc.getSingleplayerServer(); check(server != null, "Expected owned integrated quest fixture");
            var actorId = mc.player.getUUID();
            serverResult = new CompletableFuture<>();
            server.execute(() -> {
                try {
                    check(server.getPlayerCount() == 1 && server.getPlayerList().getPlayer(actorId) != null, "Quest kernel lost the connected owner");
                    var type = Class.forName("design.inherent.skyweavecompat.probe.ParachutistProgressionProbe");
                    var method = type.getDeclaredMethod("run", net.minecraft.server.MinecraftServer.class); method.setAccessible(true);
                    var result = (JsonObject)method.invoke(null, server);
                    Files.writeString(root.resolve("wingsuit-progression-server.json"), result.toString());
                    serverResult.complete(result);
                } catch (Throwable failure) { serverResult.completeExceptionally(failure); }
            });
            return false;
        }
        if (!serverResult.isDone()) return false;
        var server = serverResult.join(); check(server.get("passed").getAsBoolean(), "Original server progression/crafting failed: " + server);
        if (book == null) {
            check(mc.screen == null, "Unexpected screen before native quest book");
            var task = (ItemTask)ClientQuestFile.INSTANCE.getTask(0x38ED03F29127A33FL);
            check(task.getQuest().getId() == 0x1FC99B6CCF4C5F0AL && task.getMaxProgress() == 1, "Synced quest identity/count differs");
            var tag = TagKey.create(Registries.ITEM, ResourceLocation.parse("create_skyweave:wingsuits"));
            var expected = new TreeSet<String>();
            mc.level.registryAccess().registryOrThrow(Registries.ITEM).getTag(tag).orElseThrow()
                    .forEach(item -> expected.add(BuiltInRegistries.ITEM.getKey(item.value()).toString()));
            var displayed = new TreeSet<String>();
            task.getValidDisplayItems().forEach(stack -> displayed.add(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()));
            check(expected.size() == 17 && displayed.equals(expected), "Actual client native display choices differ from wingsuit tag");
            var options = new JsonArray(); displayed.forEach(options::add); report.add("clientDisplayChoices", options);
            report.addProperty("clientTask", task.getCodeString()); report.addProperty("clientQuestTitle", task.getQuest().getTitle().getString());
            for (var holder : mc.level.registryAccess().registryOrThrow(Registries.ITEM).getTag(tag).orElseThrow()) {
                var candidate = holder.value().getDefaultInstance(); candidate.setDamageValue(17);
                var before = candidate.copy(); check(task.test(candidate) && ItemStack.matches(before, candidate), "Synced client native task rejected/changed worn wing");
            }
            report.add("nativeServerKernels", server);
            ClientQuestFile.openBookToQuestObject(0x1FC99B6CCF4C5F0AL);
            book = mc.screen;
            report.addProperty("screenAfterOpen", book == null ? "none" : book.getClass().getName());
            // GUI-only library classes are not required by the shipping compile surface.
            var wrapperType = Class.forName("dev.ftb.mods.ftblibrary.ui.IScreenWrapper");
            check(book != null && wrapperType.isInstance(book), "Original screen has no native FTB wrapper");
            var gui = wrapperType.getMethod("getGui").invoke(book);
            var questType = Class.forName("dev.ftb.mods.ftbquests.client.gui.quests.QuestScreen");
            check(questType.isInstance(gui) && (Boolean)questType.getMethod("isViewingQuest").invoke(gui)
                    && ((dev.ftb.mods.ftbquests.quest.Quest)questType.getMethod("getViewedQuest").invoke(gui)).getId() == 0x1FC99B6CCF4C5F0AL,
                    "Original wrapped quest screen did not open the selected quest");
            report.addProperty("nativeWrappedGui", gui.getClass().getName());
            report.addProperty("nativeQuestScreen", book.getClass().getName());
            return false;
        }
        check(mc.screen == book, "Native quest book was replaced");
        if (draws >= 8 && !captured) {
            captured = true;
            Screenshot.grab(root.toFile(), "wingsuit-quest.png", mc.getMainRenderTarget(), message -> mc.execute(() -> {
                captureDone = Files.isRegularFile(root.resolve("screenshots/wingsuit-quest.png"));
            }));
        }
        if (captureDone && draws >= 10) {
            report.addProperty("nativeQuestBookDraws", draws);
            report.addProperty("nativeQuestDisplayPassed", true); return true;
        }
        return false;
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
