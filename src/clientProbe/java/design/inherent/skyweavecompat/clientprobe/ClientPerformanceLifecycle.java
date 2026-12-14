package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.mortuusars.exposure.ExposureServer;
import io.github.mortuusars.exposure.world.camera.frame.Frame;
import io.github.mortuusars.exposure.world.level.storage.ExposureData;
import io.github.mortuusars.exposure.world.level.storage.ExposureIdentifier;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Opt-in, finite save/reopen observation in the explicitly named performance test world. */
final class ClientPerformanceLifecycle {
    private final Path output;
    private final String world;
    private final String imageId;
    private final Path climateControl;
    private final boolean resourceReview;
    private final boolean placementReview;
    private final boolean punchyReview;
    private final boolean resourceOnly;
    private final JsonObject report = new JsonObject();
    private final JsonArray rows = new JsonArray();
    private final long deadline = System.nanoTime() + 720_000_000_000L;
    private CompletableFuture<JsonObject> pending;
    private WeakReference<MinecraftServer> stopped = new WeakReference<>(null);
    private int phase, ticks, cycle;
    private UUID photographer;
    private boolean profileCaptured;
    private int resourcesCycle = -1;
    private CompletableFuture<Void> resourceReload;
    private JsonObject resourcesBeforeReload;

    ClientPerformanceLifecycle() {
        try {
            Path request = Path.of(System.getProperty("skyweave_compat.probe.performanceLifecycle"));
            check(request.isAbsolute() && Files.isRegularFile(request) && Files.size(request) < 8192, "Invalid performance request");
            var input = JsonParser.parseString(Files.readString(request)).getAsJsonObject();
            world = input.get("world").getAsString();
            check(world.equals("Perf17-Lifecycle-2fecycle 202612"), "Only the retained performance test world is admitted");
            check(Files.isDirectory(FMLPaths.GAMEDIR.get().resolve("saves").resolve(world)), "Performance test world is missing");
            output = Path.of(input.get("output").getAsString());
            check(output.isAbsolute() && Files.isDirectory(output) && !Files.exists(output.resolve("result.json")), "Use a fresh prepared output directory");
            climateControl = Path.of(input.get("climateControlJar").getAsString());
            resourceReview = input.has("resourceReview") && input.get("resourceReview").getAsBoolean();
            placementReview = input.has("placementReview") && input.get("placementReview").getAsBoolean();
            punchyReview = input.has("punchyReview") && input.get("punchyReview").getAsBoolean();
            resourceOnly = input.has("resourceOnly") && input.get("resourceOnly").getAsBoolean();
            check(climateControl.isAbsolute() && Files.isRegularFile(climateControl), "Climate control is missing");
            imageId = "perf17_" + UUID.fromString(input.get("runId").getAsString()).toString().replace("-", "");
            check(!ModList.get().isLoaded("skyweave_prison"), "Unpublished Prison must not enter performance qualification");
            check(design.inherent.skyweavecompat.OptionalIntegrations.enabled(
                    design.inherent.skyweavecompat.Feature.EXPOSURE_SERVER_LIFECYCLE), "Exposure lifecycle adaptation is not active");
            report.addProperty("scope", "Two actual integrated-server sessions and normal saves; native expected-upload API and frame-history persistence, not camera capture, network dispatch, album rendering, or a full visual qualification");
            report.addProperty("world", world);
            report.addProperty("imageId", imageId);
            report.add("rows", rows);
            NeoForge.EVENT_BUS.addListener(this::tick);
        } catch (Exception failure) { throw new IllegalStateException("Performance lifecycle preparation failed", failure); }
    }

    private void tick(ClientTickEvent.Post ignored) {
        if (phase == 9) return;
        try {
            check(System.nanoTime() < deadline, "Performance lifecycle exceeded its finite window");
            var mc = Minecraft.getInstance();
            if (pending != null) {
                if (!pending.isDone()) return;
                rows.add(pending.join()); pending = null;
            }
            ticks++;
            if (phase == 0) {
                if (mc.getOverlay() != null || !(mc.screen instanceof TitleScreen)) return;
                if (!profileCaptured) {
                    report.add("profile", ClientFixtureProfile.capture());
                    if (placementReview) report.add("placementEnumeration", PlacementEnumerationReview.compare());
                    if (punchyReview) report.add("punchyResolution", PerformanceResourceReview.punchyResolution());
                    profileCaptured = true;
                }
                if (resourceOnly) {
                    report.addProperty("scope", "Title-only AP enumeration and original-body reference; no world entry or lifecycle acceptance");
                    report.addProperty("state", "pass_resource_enumeration_only"); write(); phase = 9; mc.stop(); return;
                }
                report.addProperty("state", "ready_for_recording"); write();
                if (!Files.isRegularFile(output.resolve("start.json"))) return;
                open(mc); return;
            }
            if (phase == 1) {
                if (mc.level == null || mc.player == null || mc.screen != null || ticks < 100) return;
                if (resourceReview && resourcesCycle != cycle) {
                    resourcesCycle = cycle;
                    var sample = PerformanceResourceReview.capture(mc, "world-" + cycle);
                    rows.add(sample);
                    if (cycle == 0) {
                        resourcesBeforeReload = sample;
                        resourceReload = mc.reloadResourcePacks(); phase = 5; ticks = 0; return;
                    }
                }
                var server = mc.getSingleplayerServer();
                check(server != null, "Expected the named integrated performance server");
                pending = CompletableFuture.supplyAsync(() -> observe(server), server);
                phase = 2; ticks = 0; return;
            }
            if (phase == 5) {
                if (!resourceReload.isDone() || mc.getOverlay() != null || ticks < 40) return;
                resourceReload.join(); resourceReload = null;
                var sample = PerformanceResourceReview.capture(mc, "after-reload");
                for (var key : java.util.List.of("blocks", "items", "winningResources"))
                    check(sample.get(key).equals(resourcesBeforeReload.get(key)), "Native resource reload changed " + key);
                sample.addProperty("sameSelectedGeometryAndWinningResources", true); rows.add(sample);
                resourcesBeforeReload = null; phase = 1; ticks = 0; return;
            }
            if (phase == 2) {
                if (ticks < 100) return;
                rows.add(ClientMemoryProbe.snapshot(mc));
                stopped = new WeakReference<>(mc.getSingleplayerServer());
                mc.level.disconnect(); mc.disconnect(new TitleScreen());
                phase = 3; ticks = 0; return;
            }
            if (phase == 3) {
                if (mc.level != null || mc.getSingleplayerServer() != null || mc.getOverlay() != null
                        || !(mc.screen instanceof TitleScreen) || ticks < 40) return;
                check(root("vault") == null && root("frameHistory") == null, "Stopped Exposure static roots were not released");
                var row = new JsonObject(); row.addProperty("cycle", cycle);
                row.addProperty("staticRootsReleased", true); row.addProperty("oldServerWeaklyReachable", stopped.get() != null);
                rows.add(row); cycle++; ticks = 0;
                if (cycle < 2) { open(mc); return; }
                report.addProperty("state", "awaiting_post_close_capture"); write(); phase = 4; return;
            }
            if (phase == 4) {
                if (!Files.isRegularFile(output.resolve("finish.json"))) return;
                check(root("vault") == null && root("frameHistory") == null, "Post-close Exposure roots changed");
                report.addProperty("oldServerWeaklyReachableAfterHostCapture", stopped.get() != null);
                report.addProperty("state", "pass_save_reopen_static_release"); write(); phase = 9;
                mc.stop();
            }
        } catch (Throwable failure) {
            report.addProperty("state", "failed"); report.addProperty("failure", failure.toString());
            try { write(); } catch (Exception writeFailure) { failure.addSuppressed(writeFailure); }
            phase = 9;
            throw new IllegalStateException("Performance lifecycle failed; preserve its partial result", failure);
        }
    }

    private void open(Minecraft mc) {
        check(mc.level == null && mc.getSingleplayerServer() == null, "Previous performance session is not closed");
        phase = 1; ticks = 0;
        mc.createWorldOpenFlows().openWorld(world, () -> mc.setScreen(new TitleScreen()));
    }

    private JsonObject observe(MinecraftServer server) {
        check(server.overworld().getSeed() == 17122026L, "Performance world seed differs");
        var repository = ExposureServer.exposureRepository();
        var row = new JsonObject(); row.addProperty("cycle", cycle);
        try {
            var provider = Class.forName("com.copycatsplus.copycats.utility.LogicalSidedProvider").getDeclaredField("server");
            provider.setAccessible(true);
            var nativeSupplier = (java.util.function.Supplier<?>) provider.get(null);
            check(nativeSupplier.get() == server, "Copycats native supplier lost the active server");
            boolean weakCapture = false;
            for (var field : nativeSupplier.getClass().getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
                field.setAccessible(true); var value = field.get(nativeSupplier);
                check(!(value instanceof MinecraftServer)
                        && !(value instanceof net.neoforged.neoforge.event.server.ServerStartingEvent),
                        "Copycats supplier still captures a strong server owner");
                weakCapture |= value instanceof WeakReference<?>;
            }
            check(weakCapture, "Copycats weak server capture was not installed");
            var module = Class.forName("com.weaversworkshop.grapplemod.compat.sable.SableCompatModule");
            var instance = module.getMethod("getInstance").invoke(null);
            var journal = module.getDeclaredField("lastSeen"); journal.setAccessible(true);
            var map = (java.util.Map<?, ?>)journal.get(instance);
            check(map instanceof java.util.WeakHashMap && map.containsKey(server.overworld()), "Grapple/Sable active world tracking differs");
            row.addProperty("copycatsActiveServerRetained", true);
            row.addProperty("copycatsSupplierCapturesWeakReference", true);
            row.addProperty("grappleActiveWorldJournalRetained", true);
        } catch (ReflectiveOperationException failure) { throw new IllegalStateException("Native lifetime ownership observation failed", failure); }
        if (cycle == 0) {
            try { row.add("climateReuse", ClimateReuseReview.compare(server, climateControl)); }
            catch (Exception failure) { throw new IllegalStateException("Native climate equivalence failed", failure); }
            var player = server.getPlayerList().getPlayers().getFirst(); photographer = player.getUUID();
            var data = new ExposureData(2, 2, new byte[]{0, 1, 2, 3},
                    ExposureData.EMPTY.getPaletteId(), ExposureData.Tag.EMPTY);
            var callbacks = new AtomicInteger();
            repository.expect(player, imageId, (owner, id) -> callbacks.incrementAndGet());
            repository.receiveClientUpload(player, imageId, data);
            check(callbacks.get() == 1 && repository.load(imageId).getData().orElseThrow().equals(data), "Native expected upload was not accepted exactly once");
            ExposureServer.frameHistory().add(photographer,
                    Frame.create().setIdentifier(ExposureIdentifier.id(imageId)).toImmutable());
            row.addProperty("nativeExpectedUploadAccepted", true);
        } else {
            var data = repository.load(imageId).getData().orElseThrow();
            check(data.getWidth() == 2 && data.getHeight() == 2
                    && java.util.Arrays.equals(data.getPixels(), new byte[]{0, 1, 2, 3}), "Normal stop/reopen lost the accepted image");
            check(ExposureServer.frameHistory().getFramesOf(photographer).stream()
                    .anyMatch(frame -> frame.identifier().equals(ExposureIdentifier.id(imageId))), "Normal stop/reopen lost native frame history");
            row.addProperty("imageAndFrameHistoryPersisted", true);
        }
        return row;
    }

    private Object root(String name) throws Exception {
        var field = ExposureServer.class.getDeclaredField(name); field.setAccessible(true); return field.get(null);
    }

    private void write() throws Exception {
        Files.writeString(output.resolve("result.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report) + "\n");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
