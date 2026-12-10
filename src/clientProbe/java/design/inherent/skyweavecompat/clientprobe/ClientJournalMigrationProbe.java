/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;
import org.infernalstudios.questlog.QuestlogClient;
import org.infernalstudios.questlog.client.gui.screen.QuestDetails;
import org.infernalstudios.questlog.core.quests.rewards.ItemReward;

/** Native client reward/tooltip and page witness; uses only the two owned migration definitions. */
final class ClientJournalMigrationProbe {
    private static Object lastScreen;
    private static long frames;
    static void register() {
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ScreenEvent.Render.Post event) -> {
            if (!(event.getScreen() instanceof QuestDetails)) return;
            if (lastScreen != event.getScreen()) { lastScreen = event.getScreen(); frames = 0; }
            frames++;
        });
    }
    static void observe(Path root, Minecraft mc, JsonObject command) throws Exception {
        if (!Boolean.getBoolean("skyweave_compat.probe.journalMigration")) throw new IllegalStateException("Select the owned journal migration fixture");
        var result = new JsonObject();
        if (command.has("main") && command.get("main").getAsBoolean()) {
            var preferences = org.infernalstudios.questlog.Questlog.getConfig().preferences;
            boolean sorted = command.get("sorted").getAsBoolean();
            preferences.completedQuestsLast = sorted;
            preferences.uncollectedQuestsFirst = sorted;
            org.infernalstudios.questlog.Questlog.saveConfig();
            mc.setScreen(new org.infernalstudios.questlog.client.gui.screen.QuestlogScreen(mc.screen));
            result.addProperty("completedQuestsLast", preferences.completedQuestsLast);
            result.addProperty("uncollectedQuestsFirst", preferences.uncollectedQuestsFirst);
        }
        result.addProperty("screenIdentity", System.identityHashCode(mc.screen));
        var id = ResourceLocation.parse("questlog:portfolio8/claims");
        var quest = QuestlogClient.getLocal().getQuest(id);
        result.addProperty("present", quest != null);
        if (quest != null) {
            if (command.has("reopen") && command.get("reopen").getAsBoolean()) mc.setScreen(new QuestDetails(null, quest));
            var stack = ((ItemReward) quest.rewards.getFirst()).getStack().copy();
            result.addProperty("name", stack.getHoverName().getString()); result.addProperty("count", stack.getCount());
            var data = stack.get(DataComponents.CUSTOM_DATA);
            result.addProperty("marker", data == null ? -1 : data.copyTag().getInt("portfolio8"));
            result.addProperty("interfaceEnabled", design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.QUESTLOG_INTERFACE));
            result.addProperty("screen", mc.screen == null ? "none" : mc.screen.getClass().getName());
            result.addProperty("screenFrames", lastScreen == mc.screen ? frames : 0);
            if (mc.screen instanceof QuestDetails details) {
                result.addProperty("shownQuest", details.quest.getId().toString());
                var info = QuestDetails.class.getDeclaredField("info"); info.setAccessible(true); var pane = info.get(details);
                result.addProperty("informationPane", pane == null ? "none" : pane.getClass().getName());
            }
            var tooltip = new com.google.gson.JsonArray();
            stack.getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(mc.level), mc.player,
                    net.minecraft.world.item.TooltipFlag.NORMAL).forEach(line -> tooltip.add(line.getString()));
            result.add("nativeTooltip", tooltip);
        }
        ProbeStateFiles.write(root.resolve("journal-migration-proof.json"), result.toString());
    }
    static void reload(Path root, Minecraft mc) {
        if (!Boolean.getBoolean("skyweave_compat.probe.journalMigration") || mc.getSingleplayerServer() == null)
            throw new IllegalStateException("Owned integrated journal fixture required");
        mc.setScreen(null);
        var server = mc.getSingleplayerServer();
        server.submit(() -> {
            try {
                var file = root.resolve("config/questlog/quests/portfolio8/claims.json");
                if (!file.toRealPath().startsWith(root.toRealPath()) || Files.size(file) > 16384)
                    throw new IllegalStateException("Foreign journal definition refused");
                var json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                json.getAsJsonArray("rewards").get(0).getAsJsonObject().getAsJsonObject("components")
                        .addProperty("minecraft:custom_name", "\"Reloaded component reward\"");
                Files.writeString(file, json.toString());
                var result = new java.util.concurrent.atomic.AtomicInteger(Integer.MIN_VALUE);
                var succeeded = new java.util.concurrent.atomic.AtomicBoolean();
                var source = server.createCommandSourceStack().withCallback((success, value) -> { succeeded.set(success); result.set(value); });
                server.getCommands().performPrefixedCommand(source, "questlog reload");
                var proof = new JsonObject(); proof.addProperty("commandResult", result.get()); proof.addProperty("commandSucceeded", succeeded.get());
                proof.addProperty("definitionWritten", true);
                ProbeStateFiles.write(root.resolve("journal-migration-reload.json"), proof.toString());
            } catch (Exception failure) {
                var proof = new JsonObject(); proof.addProperty("error", failure.toString());
                try { ProbeStateFiles.write(root.resolve("journal-migration-reload.json"), proof.toString()); }
                catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
            }
            return null;
        });
    }
}
