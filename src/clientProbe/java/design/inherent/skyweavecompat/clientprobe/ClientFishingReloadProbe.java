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
    static void measurements(ServerPlayer player, Path session, JsonObject proof, Consumer<JsonObject> done) throws Exception {
        new MeasurementReload(player, session, proof, done).next();
    }

    /** A bounded native valid→syntax failure→domain failure→repair→unselect sequence, preserving prior pack selection. */
    private static final class MeasurementReload {
        final ServerPlayer player; final MinecraftServer server; final Path root, file;
        final JsonObject proof; final Consumer<JsonObject> done; final java.util.List<String> originalPacks;
        final JsonArray rows = new JsonArray(); final byte[] base; final com.google.gson.JsonObject changed;
        final net.minecraft.world.item.ItemStack keeper; final String keeperBefore;
        final design.inherent.skyweavecompat.fishing.FishSpecimen initial;
        int stage;
        MeasurementReload(ServerPlayer player, Path session, JsonObject proof, Consumer<JsonObject> done) throws Exception {
            this.player = player; server = player.server; this.proof = proof; this.done = done;
            root = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("skyweave-fishing-e-reload-" + session.getFileName());
            require(!Files.exists(root), "Measurement reload fixture already exists");
            file = root.resolve("data/skyweave_compat/fishing_measurements/default.json");
            originalPacks = java.util.List.copyOf(server.getPackRepository().getSelectedIds());
            try (var input = server.getResourceManager().getResourceOrThrow(design.inherent.skyweavecompat.fishing.PhysicalMeasurements.FILE).open()) {
                base = input.readNBytes(4 * 1024 * 1024 + 1); require(base.length <= 4 * 1024 * 1024, "Profile exceeds fixture read limit");
            }
            changed = com.google.gson.JsonParser.parseString(new String(base, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            changed.addProperty("model", "native-reload-control");
            var length = changed.getAsJsonObject("lengths").getAsJsonObject("tide:bluegill");
            for (String key : java.util.List.of("typicalLowCm", "typicalHighCm", "minimumCm", "maximumCm")) length.addProperty(key, length.get(key).getAsDouble() * 2);
            keeper = sample(); keeperBefore = keeper.save(player.registryAccess()).toString();
            initial = design.inherent.skyweavecompat.fishing.FishSpecimens.read(keeper).orElseThrow();
            proof.add("cases", rows); proof.addProperty("originalProfileSHA256", com.google.common.hash.Hashing.sha256().hashBytes(base).toString());
            Files.createDirectories(file.getParent()); Files.writeString(root.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":48,\"description\":\"Owned Phase E measurement reload control\"}}", java.nio.file.StandardOpenOption.CREATE_NEW);
        }
        net.minecraft.world.item.ItemStack sample() {
            var item = new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("tide:bluegill")));
            double min = Catches.minWeight(item.getItem()), max = Catches.maxWeight(item.getItem());
            double weight = (min + max) / 2;
            design.inherent.skyweavecompat.fishing.PhysicalMeasurements.bind(player, item, weight, weight / max, CatchRoll.power(item.getItem(), weight));
            require(design.inherent.skyweavecompat.fishing.FishSpecimens.read(item).isPresent(), "Measurement policy did not bind native input"); return item;
        }
        void next() {
            try {
                if (stage == 5) {
                    require(java.util.List.copyOf(server.getPackRepository().getSelectedIds()).equals(originalPacks), "Original selected data packs not restored");
                    proof.addProperty("status", "PASS"); proof.addProperty("fixtureRetainedDisabled", root.toString());
                    proof.addProperty("scope", "Actual server data reload with future prospective binds, syntax/domain failures retaining previous policy, original-byte repair and original selected-pack restoration. Existing keeper item exact throughout; no native catch/reward, world migration, or client performance claim.");
                    done.accept(proof); return;
                }
                String bytes = switch(stage) {
                    case 0 -> changed.toString();
                    case 1 -> "{\"schema\":2,";
                    case 2 -> { var invalid = changed.deepCopy(); invalid.addProperty("giantStartRank", 1.5); yield invalid.toString(); }
                    default -> new String(base, java.nio.charset.StandardCharsets.UTF_8);
                };
                Files.writeString(file, bytes);
                server.getPackRepository().reload();
                var selected = new ArrayList<>(originalPacks); String id = "file/" + root.getFileName();
                if (stage != 4) selected.add(id);
                int current = stage; var row = new JsonObject(); row.addProperty("stage", current); row.addProperty("profileSHA256", com.google.common.hash.Hashing.sha256().hashString(bytes, java.nio.charset.StandardCharsets.UTF_8).toString()); rows.add(row);
                server.reloadResources(selected).whenComplete((ignored, failure) -> server.execute(() -> {
                    try {
                        row.addProperty("reloadSucceeded", failure == null); if (failure != null) row.addProperty("failure", failure.toString());
                        require((failure == null) == (current != 1 && current != 2), "Unexpected measurement reload outcome: " + row);
                        var body = design.inherent.skyweavecompat.fishing.FishSpecimens.read(sample()).orElseThrow();
                        boolean modified = current < 3;
                        require(Math.abs(body.lengthCm() - initial.lengthCm() * (modified ? 2 : 1)) < 1e-8
                                && body.model().equals(modified ? "native-reload-control" : initial.model()), "Future bind does not use retained/repaired policy");
                        require(keeper.save(player.registryAccess()).toString().equals(keeperBefore), "Reload rewrote existing specimen");
                        row.addProperty("lengthCm", body.lengthCm()); row.addProperty("model", body.model()); row.addProperty("keeperUnchanged", true); row.addProperty("status", "PASS"); stage++; next();
                    } catch (Throwable problem) { fail(problem); }
                }));
            } catch (Throwable problem) { fail(problem); }
        }
        void fail(Throwable failure) {
            proof.addProperty("status", "FAIL"); proof.addProperty("error", failure.toString());
            // Preserve the failed bytes; still restore the caller's exact pack selection through the native route.
            server.reloadResources(originalPacks).whenComplete((ignored, restoreFailure) -> server.execute(() -> {
                proof.addProperty("originalPacksRestoreSucceeded", restoreFailure == null);
                if (restoreFailure != null) proof.addProperty("restoreFailure", restoreFailure.toString());
                done.accept(proof);
            }));
        }
    }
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
