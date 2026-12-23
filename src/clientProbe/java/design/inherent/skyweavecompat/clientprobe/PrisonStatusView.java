/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import design.inherent.skyweaveprison.PrisonContent;
import design.inherent.skyweaveprison.PrisonServer;
import design.inherent.skyweaveprison.state.NodeLedger;
import design.inherent.skyweaveprison.state.PrisonData;
import design.inherent.skyweaveprison.world.SpatialPrisonGenerator;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.level.GameType;

/** One real client command on an arranged standing tile. Keep the ordinary
 * HUD and chat history intact. The completed image still needs human review. */
final class PrisonStatusView {
    private static final String PREFIX = "skyweave_prison.status.";
    private final JsonObject report = new JsonObject();
    private final Snapshot before;
    private final String expected;
    private final GuiMessage previous;
    private final int sent;
    private GuiMessage reply;

    record Snapshot(UUID actor, UUID world, String provider, BlockPos feet,
                    boolean visited, boolean discovered, Set<String> history) {}

    static Snapshot observe(ServerPlayer player, BlockPos feet, BlockPos exit) {
        return observe(player, feet, exit, false);
    }

    static Snapshot observe(ServerPlayer player, BlockPos feet, BlockPos exit, boolean discovered) {
        var level = player.serverLevel();
        require(level.dimension().equals(PrisonContent.DIMENSION) && player.blockPosition().equals(feet)
                && player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL && player.onGround(),
                "Server must be standing on the arranged approach");
        var generator = (SpatialPrisonGenerator)level.getChunkSource().getGenerator();
        var main = generator.mainAt(exit);
        var chunk = level.getChunkSource().getChunkNow(exit.getX() >> 4, exit.getZ() >> 4);
        require(main != null && chunk != null && chunk.getBlockState(exit).is(PrisonContent.EXIT.get()),
                "Missing mapped exit");
        var island = new NodeLedger.Island(generator.providerIdentity(), main.key());
        var ledger = PrisonData.get(player.server).ledger();
        var id = player.getUUID();
        var state = PrisonServer.returnStatus(player);
        require(state != null && !state.pending() && state.activeTrips() == 0 && state.contact().isEmpty()
                && ledger.earned(id, island, NodeLedger.Fact.DISCOVERY) == discovered, "Unexpected exit contact or discovery");
        return new Snapshot(id, ledger.world(), generator.providerIdentity(), feet,
                ledger.earned(id, island, NodeLedger.Fact.VISIT), discovered, ledger.visits().getOrDefault(id, Set.of()));
    }

    PrisonStatusView(Minecraft mc, Snapshot before, boolean near, JsonObject parent) throws Exception {
        this.before = before;
        expected = PREFIX + (!near ? "away" : before.visited() ? "visited" :
                before.discovered() ? "discovered" : "unvisited");
        previous = newest(mc);
        sent = mc.gui.getGuiTicks();
        parent.add("pendingStatus", report);
        report.addProperty("actor", before.actor().toString());
        report.addProperty("world", before.world().toString());
        report.addProperty("provider", before.provider());
        report.addProperty("feet", before.feet().toShortString());
        report.addProperty("visited", before.visited());
        report.addProperty("discovered", before.discovered());
        report.addProperty("sent", sent);
        report.addProperty("expected", expected);
        visible(mc);
        mc.player.connection.sendCommand("prison status");
    }

    boolean ready(Minecraft mc) throws Exception {
        visible(mc);
        int now = mc.gui.getGuiTicks();
        require(now >= sent && now - sent <= 100, "Status chat did not settle within 100 GUI ticks");
        var latest = newest(mc);
        if (reply == null) {
            if (latest == previous || latest == null) return false;
            var contents = latest.content().getContents();
            if (!(contents instanceof TranslatableContents translated) || !translated.getKey().startsWith(PREFIX))
                return false;
            reply = latest;
            report.addProperty("key", translated.getKey());
            report.addProperty("text", reply.content().getString());
            report.addProperty("added", reply.addedTime());
            report.addProperty("language", mc.getLanguageManager().getSelected());
            require(translated.getKey().equals(expected) && translated.getArgs().length == 0
                    && I18n.exists(expected) && reply.content().getString().equals(I18n.get(expected))
                    && reply.addedTime() >= sent, "Unexpected client status message");
        }
        require(latest == reply, "Status message displaced before capture");
        return now - reply.addedTime() >= 2;
    }

    void finish(Minecraft mc, Snapshot after, JsonObject frame, Path image) throws Exception {
        require(before.equals(after), "Status query changed the player, world, history or position");
        report.addProperty("captured", mc.gui.getGuiTicks());
        report.addProperty("unchanged", true);
        report.addProperty("frameSha256", HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(image))));
        frame.add("status", report);
    }

    private void visible(Minecraft mc) {
        require(mc.player.getUUID().equals(before.actor()) && mc.player.blockPosition().equals(before.feet())
                && mc.player.onGround() && mc.options.getCameraType().isFirstPerson()
                && !mc.options.hideGui && mc.options.chatVisibility().get() == ChatVisiblity.FULL,
                "Visible first-person chat and stationary player required");
    }

    // Inspect the displayed history, as in ClientOnboardingProbe. Never log unrelated chat.
    private static List<?> messages(Minecraft mc) throws Exception {
        var field = ChatComponent.class.getDeclaredField("allMessages");
        field.setAccessible(true);
        return (List<?>)field.get(mc.gui.getChat());
    }

    static GuiMessage newest(Minecraft mc) throws Exception {
        var messages = messages(mc);
        return messages.isEmpty() ? null : (GuiMessage)messages.getFirst();
    }

    static void refusal(Minecraft mc, JsonObject frame, boolean discovered) throws Exception {
        String key = "skyweave_prison.travel.unvisited";
        var replies = new com.google.gson.JsonArray();
        frame.add("exitReplies", replies);
        int count = 0;
        // ChatComponent stores newest first. Keep only personal exit feedback.
        for (var message : messages(mc).reversed()) {
            if (!(message instanceof GuiMessage line)
                    || !(line.content().getContents() instanceof TranslatableContents text)) continue;
            String id = text.getKey();
            if (!id.startsWith(PREFIX) && !id.startsWith(key) && !id.startsWith("skyweave_prison.travel.visit_required"))
                continue;
            require(text.getArgs().length == 0 && I18n.exists(id)
                    && line.content().getString().equals(I18n.get(id)), "Untranslated exit feedback");
            var entry = new JsonObject();
            entry.addProperty("key", id);
            entry.addProperty("added", line.addedTime());
            replies.add(entry);
            if (!id.startsWith(PREFIX)) {
                require(id.equals(key), "Unexpected repeat or paused refusal");
                frame.addProperty("refusalText", line.content().getString());
                frame.addProperty("refusalAdded", line.addedTime());
                count++;
            }
        }
        frame.addProperty("refusals", count);
        require(count == (discovered ? 1 : 0) && replies.size() == (discovered ? 3 : 1),
                "Wrong number of native exit messages");
    }

    private static void require(boolean value, String message) {
        if (!value) throw new IllegalStateException(message);
    }
}
