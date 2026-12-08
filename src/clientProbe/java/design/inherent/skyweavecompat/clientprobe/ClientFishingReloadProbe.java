package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.tackle.CatchRoll;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.level.storage.LevelResource;

/** Original resource reload and catch consumers, including a rejected profile and repair. */
final class ClientFishingReloadProbe {
    private final ServerPlayer player;
    private final MinecraftServer server;
    private final TackleEntity tackle;
    private final JsonObject proof;
    private final Consumer<JsonObject> done;
    private final JsonArray rows = new JsonArray();
    private final Path root;
    private int stage;

    private ClientFishingReloadProbe(ServerPlayer player, TackleEntity tackle, JsonObject proof, Consumer<JsonObject> done) {
        this.player = player;
        this.server = player.server;
        this.tackle = tackle;
        this.proof = proof;
        this.done = done;
        this.root = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("skyweave-fishing-fixture");
        proof.add("profileReloads", rows);
    }

    static void start(ServerPlayer player, TackleEntity tackle, JsonObject proof, Consumer<JsonObject> done) {
        var observer = new ClientFishingReloadProbe(player, tackle, proof, done);
        observer.next();
    }

    private void next() {
        try {
            if (stage == 3) {
                proof.addProperty("profileReloadScope", "Actual server data reload: zero-fish policy, rejected out-of-domain profile with retained policy, then repaired defaults. No saved-world migration or balance claim.");
                tackle.discard();
                done.accept(proof);
                return;
            }
            Files.createDirectories(root.resolve("data/skyweave_compat/fishing_populations"));
            Files.writeString(root.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":48,\"description\":\"Disposable fishing reload control\"}}");
            String profile = switch (stage) {
                case 0 -> "{\"schema\":1,\"regionWidth\":512,\"residentFraction\":0,\"visitorWeight\":0}";
                case 1 -> Boolean.getBoolean("skyweave_compat.probe.fishingReload.malformed")
                        ? "{\"schema\":1,"
                        : "{\"schema\":1,\"regionWidth\":512,\"residentFraction\":2,\"visitorWeight\":0}";
                default -> "{\"schema\":1,\"regionWidth\":512,\"residentFraction\":0.35,\"visitorWeight\":0.03}";
            };
            Files.writeString(root.resolve("data/skyweave_compat/fishing_populations/default.json"), profile);
            var row = new JsonObject();
            row.addProperty("stage", stage);
            row.addProperty("profile", profile);
            rows.add(row);
            server.getPackRepository().reload();
            var selected = new ArrayList<>(server.getPackRepository().getSelectedIds());
            String pack = "file/skyweave-fishing-fixture";
            require(server.getPackRepository().getAvailableIds().contains(pack), "Fixture data pack not discovered");
            if (!selected.contains(pack)) selected.add(pack);
            int current = stage;
            server.reloadResources(selected).whenComplete((ignored, failure) -> server.execute(() -> {
                try {
                    row.addProperty("reloadSucceeded", failure == null);
                    if (failure != null) row.addProperty("failure", failure.toString());
                    int fish = 0, empty = 0;
                    var counts = new java.util.TreeMap<String, Integer>();
                    for (int draw = 0; draw < 384; draw++) {
                        var items = CatchRoll.roll(tackle);
                        if (items.isEmpty()) empty++;
                        else {
                            var first = items.getFirst();
                            if (first.is(ItemTags.FISHES) || Catches.isFish(first.getItem())) fish++;
                            counts.merge(BuiltInRegistries.ITEM.getKey(first.getItem()).toString(), 1, Integer::sum);
                        }
                    }
                    row.addProperty("fish", fish);
                    row.addProperty("empty", empty);
                    row.add("counts", new com.google.gson.Gson().toJsonTree(counts));
                    require((failure == null) == (current != 1), "Unexpected native reload outcome: " + row);
                    require(current == 2 ? fish > 0 : fish == 0, "Native catch consumer did not use expected policy: " + row);
                    row.addProperty("status", "PASS");
                    stage++;
                    next();
                } catch (Throwable problem) { fail(problem); }
            }));
        } catch (Throwable failure) { fail(failure); }
    }

    private void fail(Throwable failure) {
        proof.addProperty("status", "FAIL");
        proof.addProperty("reloadError", failure.toString());
        tackle.discard();
        done.accept(proof);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
