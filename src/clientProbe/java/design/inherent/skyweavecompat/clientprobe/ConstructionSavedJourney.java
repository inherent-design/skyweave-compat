package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;

/** Native saved writer and distinct-process reader. Persistent writer state is intentional. */
final class ConstructionSavedJourney {
    private final Minecraft mc;
    private final ConstructionChecks.AccessCheck access;
    private final Path output;
    private final boolean reader;
    private final JsonObject expected;
    private final long start;
    private final String writerDigest;

    ConstructionSavedJourney(Minecraft mc, ConstructionChecks.AccessCheck access, Path output, JsonObject plan, boolean reader) throws Exception {
        this.mc = mc; this.access = access; this.output = output; this.reader = reader;
        access.check();
        Path root = mc.gameDirectory.toPath().toRealPath();
        if (!mc.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toRealPath()
                .equals(root.resolve("saves/construction-review").toRealPath())) throw new IllegalStateException("Wrong saved world");
        if (reader) {
            var record = plan.getAsJsonObject("writer"); Path source = root.resolve(record.get("path").getAsString()).normalize().toRealPath();
            if (!source.startsWith(root.resolve("packet-sessions")) || !source.getFileName().toString().equals("writer-snapshot.json")
                    || !Files.isRegularFile(source, java.nio.file.LinkOption.NOFOLLOW_LINKS) || Files.size(source) > 65536)
                throw new IllegalStateException("Unexpected saved writer witness");
            writerDigest = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source)));
            if (!writerDigest.equals(record.get("sha256").getAsString())) throw new IllegalStateException("Saved writer witness changed");
            var writer = com.google.gson.JsonParser.parseString(Files.readString(source)).getAsJsonObject();
            if (writer.get("pid").getAsLong() == ProcessHandle.current().pid() || !writer.get("nativeSaveReturned").getAsBoolean())
                throw new IllegalStateException("A distinct saved-writer process is required");
            expected = writer.getAsJsonObject("snapshot");
            server(() -> { requireSnapshot(); return null; });
        } else {
            writerDigest = "none";
            server(() -> {
                ConstructionMovingJourney.seedFixture(world(), actor(), true);
                return null;
            });
            expected = server(this::snapshot);
        }
        start = server(() -> world().getGameTime());
    }

    JsonObject tick(JsonObject row) throws Exception {
        var elapsed = server(() -> { requireSnapshot(); return world().getGameTime() - start; });
        row.addProperty("stableNativeTicks", elapsed); row.addProperty("freshProcessReader", reader); row.add("expectedSavedData", expected);
        if (elapsed < 45) return null;
        var view = ConstructionSurfaceProbe.state(mc);
        if (view.get("clientStationBlocks").getAsInt() != 5 || view.get("clientStationBlockEntities").getAsInt() != 2
                || view.get("clientStationOverlays").getAsInt() != 1) return null;
        var checks = new JsonObject(); checks.addProperty("unchanged_native_components_and_cells", true);
        if (!reader) {
            boolean saved = server(() -> mc.getSingleplayerServer().saveEverything(false, true, true));
            if (!saved) throw new IllegalStateException("Native world save did not report success");
            var witness = new JsonObject(); witness.addProperty("pid", ProcessHandle.current().pid());
            witness.addProperty("nativeSaveReturned", true); witness.add("snapshot", server(this::snapshot));
            witness.addProperty("world", "construction-review"); witness.addProperty("persistentFixtureIntentional", true);
            ProbeStateFiles.write(output.resolve("writer-snapshot.json"), witness.toString());
            checks.addProperty("native_save_returned", true); row.addProperty("writerWitness", "writer-snapshot.json");
            row.addProperty("benchState", "Prepared persistent fixture for fresh reader; not empty station");
        } else {
            row.addProperty("writerWitnessSha256", writerDigest);
            server(() -> {
                requireSnapshot();
                ConstructionMovingJourney.retireSavedFixture(world(), actor());
                return null;
            });
            checks.addProperty("distinct_process_fresh_read", true);
            row.addProperty("benchState", "Exact verified fixture retired; empty station reset required");
        }
        return checks;
    }

    private JsonObject snapshot() {
        var o = new JsonObject(); o.add("mixed", ConstructionMovingJourney.savedSnapshot(world()));
        return o;
    }
    private void requireSnapshot() { var actual = snapshot(); if (!expected.equals(actual)) throw new IllegalStateException("Saved/native fixture changed: " + actual); }
    private ServerLevel world() { return mc.getSingleplayerServer().overworld(); }
    private net.minecraft.server.level.ServerPlayer actor() { return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); }
    private <T> T server(Supplier<T> action) throws Exception {
        access.check(); return mc.getSingleplayerServer().submit(() -> { try { access.check(); } catch (Exception e) { throw new IllegalStateException(e); } return action.get(); }).get(10, TimeUnit.SECONDS);
    }
}
