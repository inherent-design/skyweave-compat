/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import top.theillusivec4.curios.common.data.CuriosEntityManager;

/** Asynchronous native datapack replacement/removal in the standalone runner's owned flat world. */
final class CuriosEntityReloadProbe {
    private final MinecraftServer server;
    private final JsonObject report = new JsonObject();
    private final JsonArray epochs = new JsonArray();
    private final Consumer<ServerTickEvent.Pre> tick = this::tick;
    private List<String> original;
    private CompletableFuture<Void> reload;
    private int stage, ticks;

    CuriosEntityReloadProbe(MinecraftServer server) {
        this.server = server;
        report.addProperty("passed", false); report.add("epochs", epochs);
        NeoForge.EVENT_BUS.addListener(tick);
    }

    private void tick(ServerTickEvent.Pre event) {
        if (event.getServer() != server) return;
        try {
            check(++ticks <= 400, "Native Curios reload did not complete within 400 server ticks");
            if (stage == 0) {
                report.add("initial", CuriosEntityProbe.run(server));
                observe("initial", false);
                var cwd = Path.of("").toRealPath();
                var world = server.getWorldPath(LevelResource.ROOT).toRealPath();
                check(cwd.getFileName().toString().startsWith("skyweave-startup-") && world.startsWith(cwd)
                        && world.getFileName().toString().equals("probe-world"), "Foreign Curios reload world refused");
                var packs = server.getWorldPath(LevelResource.DATAPACK_DIR);
                check(!Files.isSymbolicLink(packs) && packs.toRealPath().startsWith(world), "Foreign datapack directory refused");
                var pack = packs.resolve("portfolio8-curios-reload"); Files.createDirectory(pack);
                write(pack.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":48,\"description\":\"Owned Curios reload witness\"}}");
                write(pack.resolve("data/skyweave_probe/tags/entity_type/curio_subjects.json"), "{\"replace\":true,\"values\":[\"minecraft:stray\"]}");
                write(pack.resolve("data/skyweave_probe/curios/entities/direct_subject.json"), "{\"replace\":true,\"entities\":[\"minecraft:skeleton\"],\"slots\":[]}");
                original = List.copyOf(server.getPackRepository().getSelectedIds());
                server.getPackRepository().reload();
                check(server.getPackRepository().getAvailableIds().contains("file/portfolio8-curios-reload"), "Owned reload pack not discovered");
                var selected = new ArrayList<>(original); selected.add("file/portfolio8-curios-reload");
                reload = server.reloadResources(selected); stage = 1;
            } else if (reload.isDone()) {
                reload.join();
                if (stage == 1) {
                    observe("replacement", true);
                    reload = server.reloadResources(original); stage = 2;
                } else {
                    observe("restored", false);
                    report.addProperty("scope", "Native reloadResources replaces/removes an owned datapack, moves a resolved entity tag and removes/restores a direct slot assignment. No equipped-player synchronization, connected client or personal save claim.");
                    finish(null);
                }
            }
        } catch (Throwable failure) { finish(failure); }
    }

    private void observe(String name, boolean replaced) {
        var manager = CuriosEntityManager.SERVER;
        boolean zombie = manager.getEntitySlots(EntityType.ZOMBIE).containsKey("portfolio8_tag");
        boolean stray = manager.getEntitySlots(EntityType.STRAY).containsKey("portfolio8_tag");
        boolean skeleton = manager.getEntitySlots(EntityType.SKELETON).containsKey("portfolio8_direct");
        check(zombie != replaced && stray == replaced && skeleton != replaced, "Stale or missing Curios assignments after " + name);
        check(!manager.getEntitySlots(EntityType.SKELETON).containsKey("portfolio8_tag"), "Unrelated entity gained tag slot");
        var row = new JsonObject(); row.addProperty("epoch", name); row.addProperty("zombieTagged", zombie);
        row.addProperty("strayTagged", stray); row.addProperty("skeletonDirect", skeleton); epochs.add(row);
    }

    private void finish(Throwable failure) {
        NeoForge.EVENT_BUS.unregister(tick);
        var parent = new JsonObject();
        report.addProperty("passed", failure == null); parent.addProperty("passed", failure == null);
        if (failure != null) { failure.printStackTrace(); report.addProperty("error", failure.toString()); }
        parent.add("curiosEntityReload", report);
        try { Files.writeString(Path.of("parachutist-content-proof.json"), parent.toString()); }
        catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
        finally { server.halt(false); }
    }
    private static void write(Path path, String value) throws Exception {
        Files.createDirectories(path.getParent()); Files.writeString(path, value, StandardOpenOption.CREATE_NEW);
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
