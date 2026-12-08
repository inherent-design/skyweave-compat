package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.li64.tide.data.item.TideItemData;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.compat.starcatcher.StarcatcherBridge;
import com.pockyl.handson_fishing.compat.tide.TideBridge;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.wdiscute.starcatcher.registry.SCDataComponents;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;

/** Winning-resource replacement and rejected-reload controls; no direct policy setter. */
final class ClientPhysicalReloadProbe {
    static void start(ServerPlayer player, TackleEntity tackle, JsonObject proof, Consumer<JsonObject> done) {
        var rows = new JsonArray();proof.add("physicalReloads", rows);
        var old = specimen(player, tackle.rod());
        new ClientPhysicalReloadProbe(player, tackle, proof, done, rows, old).next();
    }
    private final ServerPlayer player;
    private final TackleEntity tackle;
    private final JsonObject proof;
    private final Consumer<JsonObject> done;
    private final JsonArray rows;
    private final ItemStack old, original;
    private final JsonObject base;
    private int stage;
    private ClientPhysicalReloadProbe(ServerPlayer player, TackleEntity tackle, JsonObject proof,
            Consumer<JsonObject> done, JsonArray rows, ItemStack old) {
        this.player = player;this.tackle = tackle;this.proof = proof;this.done = done;this.rows = rows;
        this.old = old;this.original = old.copy();
        try (var input = player.server.getResourceManager().getResourceOrThrow(
                design.inherent.skyweavecompat.fishing.PhysicalMeasurements.FILE).openAsReader()) {
            base = JsonParser.parseReader(input).getAsJsonObject();
        } catch (java.io.IOException problem) { throw new IllegalStateException(problem); }
    }
    private void next() {
        try {
            if (stage == 4) {
                require(ItemStack.matches(old, original), "A data reload rewrote an existing specimen");
                proof.addProperty("physicalReloadScope", "Native server reload with winning per-species override, malformed syntax, invalid mass, and repair. Rejected changes retain the previous complete policy and an existing catch stays exact; no cold persistence claim.");
                tackle.discard();done.accept(proof);return;
            }
            var server = player.server;
            Path root = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("physical-reload-fixture");
            Path file = root.resolve("data/skyweave_compat/fishing_measurements/default.json");
            Files.createDirectories(file.getParent());
            Files.writeString(root.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":48,\"description\":\"Disposable physical profile override\"}}");
            JsonObject data = base.deepCopy();
            data.getAsJsonObject("fish").getAsJsonObject("tide:bluegill")
                    .addProperty("referenceMassGrams", stage == 2 ? -1 : stage == 3 ? 225 : 450);
            Files.writeString(file, stage == 1 ? "{\"schema\":1," : data.toString());
            var row = new JsonObject();rows.add(row);row.addProperty("stage", stage);
            server.getPackRepository().reload();
            var packs = new ArrayList<>(server.getPackRepository().getSelectedIds());
            if (!packs.contains("file/physical-reload-fixture")) packs.add("file/physical-reload-fixture");
            int current = stage;
            server.reloadResources(packs).whenComplete((ignored, failure) -> server.execute(() -> {
                try {
                    boolean rejected = current == 1 || current == 2;
                    row.addProperty("reloadSucceeded", failure == null);
                    if (failure != null) {
                        var cause = failure;
                        var causes = new JsonArray();
                        while (cause != null) {causes.add(cause.toString());cause = cause.getCause();}
                        row.add("causes", causes);
                    }
                    require((failure != null) == rejected, "Unexpected actual reload outcome " + row);
                    var fish = specimen(player, tackle.rod());
                    var info = SCDataComponents.get(fish, SCDataComponents.CAUGHT_FISH_INFO);
                    double expected = current == 3 ? 225 : 450;
                    require(info != null && info.weight() == expected && info.size() == 22.5F,
                            "Landing did not use complete retained/repaired policy " + info);
                    require(ItemStack.matches(old, original), "Historical specimen changed during reload");
                    row.addProperty("nativeMassGrams", info.weight());row.addProperty("status", "PASS");
                    stage++;next();
                } catch (Throwable problem) { fail(problem); }
            }));
        } catch (Throwable failure) { fail(failure); }
    }
    private static ItemStack specimen(ServerPlayer player, ItemStack rod) {
        var fish = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("tide:bluegill")));
        Catches.write(fish, (Catches.minWeight(fish.getItem()) + Catches.maxWeight(fish.getItem())) / 2, .5, false);
        double weight = Catches.weight(fish);
        TideItemData.FISH_LENGTH.set(fish, 22.5);
        TideBridge.landed(player, fish);
        var result = StarcatcherBridge.landed(player, rod, fish, player.position(), 120, false, false);
        require(result.counted() && !result.gone() && result.instead() == null, "Reload specimen native outcome changed");
        require(Catches.weight(fish) == weight, "Reload specimen handling changed");
        return fish;
    }
    private void fail(Throwable problem) {
        proof.addProperty("status", "FAIL");proof.addProperty("physicalReloadError", problem.toString());
        tackle.discard();done.accept(proof);
    }
    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
