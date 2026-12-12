/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** One user-requested human handoff in the existing bench; never closes the game. */
final class ClientLanternInspection {
    private final Minecraft mc = Minecraft.getInstance();
    private final Path root = mc.gameDirectory.toPath();
    private final JsonObject input;
    private LanternPhysicsReview fixture;
    private boolean opened, done;
    private int readyTicks;

    ClientLanternInspection() {
        try {
            input = read("human-lantern-inspection-input.json");
            var host = read("building-authoring-fixture.json");
            var world = read("animation-packet-world.json");
            if (!input.get("owner").getAsString().equals("skyweave-animation-review")
                    || !host.get("interactive").getAsBoolean() || host.get("packet").getAsBoolean()
                    || !world.get("owner").getAsString().equals("skyweave-animation-review")
                    || !world.get("world").getAsString().equals("animation-packet-flat")
                    || world.get("floor").getAsInt() != -61
                    || !Files.isRegularFile(root.resolve("saves/animation-packet-flat/level.dat"), LinkOption.NOFOLLOW_LINKS))
                throw new IllegalStateException("Human inspection requires the existing marked owned world and interactive launcher");
            NeoForge.EVENT_BUS.addListener(this::tick);
        } catch (Exception error) { throw new IllegalStateException("Human lantern inspection refused before world actions", error); }
    }

    private JsonObject read(String name) throws Exception {
        Path file = root.resolve(name);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 128 * 1024)
            throw new IllegalStateException("Missing bounded human inspection input: " + name);
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    private void authorized() throws Exception {
        var lease = read("animation-review-lease.json");
        if (!input.get("runId").equals(lease.get("runId"))
                || lease.get("expiresEpochMillis").getAsLong() < System.currentTimeMillis())
            throw new IllegalStateException("Human inspection setup lease expired or changed");
    }

    private void tick(ClientTickEvent.Post event) {
        if (done) return;
        try {
            authorized();
            if (!opened && mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
                opened = true;
                mc.createWorldOpenFlows().openWorld("animation-packet-flat", () -> mc.setScreen(new TitleScreen()));
                return;
            }
            if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null
                    || mc.screen != null || mc.getOverlay() != null || ++readyTicks < 60) return;
            if (fixture == null) {
                var options = new JsonObject(); options.addProperty("mode", "inspect");
                options.addProperty("expectedPhysics", true);
                fixture = new LanternPhysicsReview(mc, -61, this::authorized, root, false, options);
            }
            if (!fixture.tick()) return;
            fixture.releaseInputs();
            var report = new JsonObject(); report.addProperty("status", "HUMAN_INSPECTION_READY");
            report.addProperty("runId", input.get("runId").getAsString());
            report.addProperty("world", "animation-packet-flat"); report.add("fixture", fixture.report);
            report.addProperty("automation", "Stopped permanently for this process; game stays open for user control. Five declared fixture blocks intentionally remain.");
            Files.writeString(root.resolve("human-lantern-inspection.json"), report.toString());
            done = true;
        } catch (Throwable error) {
            done = true; if (fixture != null) fixture.releaseInputs();
            try {
                var report = new JsonObject(); report.addProperty("status", "SETUP_REFUSED_GAME_LEFT_OPEN");
                report.addProperty("error", error.toString());
                Files.writeString(root.resolve("human-lantern-inspection.json"), report.toString());
            } catch (Exception ignored) { }
        }
    }
}
