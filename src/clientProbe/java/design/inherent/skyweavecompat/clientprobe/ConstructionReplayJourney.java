package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.physics.constraint.FixedConstraintConfiguration;
import dev.ryanhcode.sable.api.physics.constraint.FixedConstraintHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Native recorder/export/replay-seek journey on the existing owned bench; no recorded-packet synthesis. */
final class ConstructionReplayJourney {
    private static final BlockPos AT = new BlockPos(6, 83, 0);
    private final Minecraft mc;
    private final ConstructionChiselJourney.AccessCheck access;
    private final Path output;
    private final Class<?> flashback;
    private final ServerSubLevel body;
    private final BlockPos center;
    private final UUID actorId;
    private final UUID fixtureId;
    private final net.minecraft.client.server.IntegratedServer originalServer;
    private final JsonArray serverOriginal;
    private final JsonObject evidence = new JsonObject();
    private FixedConstraintHandle pin;
    private Object recorder, replayServer;
    private Path recording, archive;
    private JsonObject capturedA;
    private int phase, waited, tickA, tickB, nextSeek;
    private long since;
    private boolean busy;
    private boolean consumerMode, requireDh, cameraArmed, frameCaptured;
    private long cameraFrame;
    private int barrierId;
    private UUID replayViewerId;
    private Object cameraLevel;
    private java.util.concurrent.CompletableFuture<JsonObject> processed;
    private JsonObject processedWitness;
    private ConstructionReplayConsumerWitness consumer;

    ConstructionReplayJourney(Minecraft mc, ConstructionChiselJourney.AccessCheck access, Path output) throws Exception {
        this.mc = mc; this.access = access; this.output = output;
        flashback = Class.forName("com.moulberry.flashback.Flashback");
        Class.forName("dev.flashbackfix.compat.SableCompat");
        originalServer = mc.getSingleplayerServer(); actorId = mc.player.getUUID();
        if (flashback.getField("RECORDER").get(null) != null || (boolean) flashback.getMethod("isInReplay").invoke(null))
            throw new IllegalStateException("Foreign recorder/replay before construction capture");
        serverOriginal = server(() -> ConstructionMovingJourney.seedFixture(world(), actor(), true));
        body = server(() -> SubLevelAssemblyHelper.assembleBlocks(world(), AT, ConstructionMovingJourney.fixturePositions(true), BoundingBox3i.from(ConstructionMovingJourney.fixturePositions(true))));
        center = body.getPlot().getCenterBlock(); fixtureId = body.getUniqueId();
        server(() -> { pin(); return null; });
        evidence.addProperty("scope", "Native client-visible Sable plot/material/cell capture and original seek reconstruction, not secret server inventory capture or all replay renderers");
        evidence.addProperty("body", body.getUniqueId().toString());
        evidence.add("authoritativeOriginalFixture", serverOriginal);
    }

    ConstructionReplayJourney(Minecraft mc, ConstructionChiselJourney.AccessCheck access, Path output, JsonObject proof, boolean requireDh) throws Exception {
        this.mc = mc; this.access = access; this.output = output; this.requireDh = requireDh; consumerMode = true;
        boolean loadedDh = design.inherent.skyweavecompat.OptionalIntegrations.selection().enabled(design.inherent.skyweavecompat.Feature.FLASHBACK_DH_LEVELS);
        if (loadedDh != requireDh) throw new IllegalStateException("Native loaded replay-DH feature disagrees with explicit control");
        flashback = Class.forName("com.moulberry.flashback.Flashback");
        originalServer = mc.getSingleplayerServer(); actorId = mc.player.getUUID();
        if (flashback.getField("RECORDER").get(null) != null || (boolean) flashback.getMethod("isInReplay").invoke(null)) throw new IllegalStateException("Foreign recorder/replay before archive reader");
        Path root = mc.gameDirectory.toPath().toRealPath();
        String selected = proof.get("result").getAsString();
        if (!selected.equals("packet-sessions/0076/native-result.json")) throw new IllegalStateException("Only qualified76 archive selected");
        Path source = root.resolve(selected);
        if (!Files.isRegularFile(source, java.nio.file.LinkOption.NOFOLLOW_LINKS) || Files.size(source) > 262144) throw new IllegalStateException("Missing bounded original76 result");
        String digest = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source)));
        if (!digest.equals(proof.get("sha256").getAsString())) throw new IllegalStateException("Original76 evidence changed");
        var result = com.google.gson.JsonParser.parseString(Files.readString(source)).getAsJsonObject();
        var row = result.getAsJsonArray("cases").get(0).getAsJsonObject();
        if (!row.get("id").getAsString().equals("construction_replay_seek") || !row.get("status").getAsString().equals("pass")) throw new IllegalStateException("Unqualified76 native result");
        var original = row.getAsJsonObject("nativeReplayJourney");
        if (!original.get("archive").getAsString().equals("construction-native-replay.zip")) throw new IllegalStateException("Unexpected76 native archive path");
        archive = source.getParent().resolve("construction-native-replay.zip");
        if (!Files.isRegularFile(archive, java.nio.file.LinkOption.NOFOLLOW_LINKS) || Files.size(archive) > 64L * 1024 * 1024) throw new IllegalStateException("Missing bounded76 archive");
        String archiveHash = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(archive)));
        if (!archiveHash.equals(original.get("archiveSha256").getAsString()) || !archiveHash.equals(proof.get("archiveSha256").getAsString())) throw new IllegalStateException("Original76 archive changed");
        capturedA = original.getAsJsonObject("recordedClientA").deepCopy(); fixtureId = UUID.fromString(capturedA.get("uuid").getAsString());
        tickA = original.get("tickA").getAsInt(); tickB = original.get("tickB").getAsInt();
        if (tickA != 63 || tickB != 89 || !clientStationEmpty() || !SubLevelContainer.getContainer(mc.level).getAllSubLevels().isEmpty()) throw new IllegalStateException("Unexpected archive reader baseline");
        body = null; center = null; serverOriginal = null;
        evidence.addProperty("scope", "Qualified76 archive reused without recording; actual processed server tick, original client ping return, world-render frames and selected DH lifecycle");
        evidence.addProperty("original76ResultSha256", digest); evidence.addProperty("archiveSha256", archiveHash);
        evidence.addProperty("requireNativeDh", requireDh); evidence.addProperty("body", fixtureId.toString());
        consumer = new ConstructionReplayConsumerWitness();
        mc.setScreen(new PauseScreen(true)); advance(7);
    }

    void renderFrame() throws Exception {
        if (!consumerMode || phase != 10 || !cameraArmed || frameCaptured || mc.level != cameraLevel || mc.level == null || mc.screen != null || mc.getOverlay() != null || !mc.isWindowActive()) return;
        if (mc.getCameraEntity() != mc.player) throw new IllegalStateException("Native replay observer camera owner changed before capture");
        if (consumer.worldFrames() - cameraFrame < 6) return;
        if (ConstructionSurfaceProbe.capture(mc, output.resolve("replay-seeks").resolve(String.format("%02d", nextSeek)).resolve("frame.jpg"))) frameCaptured = true;
    }

    int phase() { return phase; }

    JsonObject tick(JsonObject row) throws Exception {
        if (busy) return null;
        access.check();
        if (!mc.isWindowActive()) throw new IllegalStateException("Native construction replay interrupted by window focus loss");
        if (++waited > 1800) throw new IllegalStateException("Native construction replay phase timed out: " + phase);
        row.addProperty("replayPhase", phase); row.add("nativeReplayJourney", evidence);
        if (consumerMode && phase >= 9 && phase <= 12) {
            var progress = new JsonObject(); progress.addProperty("phase", phase); progress.addProperty("waitedTicks", waited);
            progress.addProperty("screen", mc.screen == null ? "none" : mc.screen.getClass().getName());
            progress.addProperty("overlay", mc.getOverlay() == null ? "none" : mc.getOverlay().getClass().getName());
            progress.addProperty("cameraArmed", cameraArmed); progress.addProperty("frameCaptured", frameCaptured);
            progress.addProperty("worldFramesAfterCamera", consumer.worldFrames() - cameraFrame);
            progress.addProperty("pingAcknowledged", consumer.acknowledged(barrierId));
            if (processedWitness != null) progress.add("serverProcessed", processedWitness.deepCopy());
            progress.add("nativeDh", consumer.snapshot()); evidence.add("consumerProgress", progress);
        }
        if (mc.getOverlay() != null) return null;
        if (phase == 0) {
            if (clientBody() == null) return null;
            flashback.getMethod("startRecordingReplay").invoke(null);
            recorder = flashback.getField("RECORDER").get(null);
            if (recorder == null) throw new IllegalStateException("Original native recorder did not start");
            advance(1); return null;
        }
        if (phase == 1) {
            if (!(boolean) recorder.getClass().getMethod("readyToWrite").invoke(recorder) || writtenTicks() < 20) return null;
            server(() -> {
                pin.remove(); pipeline().addLinearAndAngularVelocity(body, new Vector3d(2, 0, 0), new Vector3d(0, .2, 0));
                pipeline().wakeUp(body); since = world().getGameTime(); return null;
            }); advance(2); return null;
        }
        if (phase == 2) {
            if (server(() -> world().getGameTime()) - since < 20) return null;
            server(() -> { pin(); return null; }); since = writtenTicks(); advance(3); return null;
        }
        if (phase == 3) {
            if (writtenTicks() - since < 25 || clientBody() == null) return null;
            capturedA = clientSample(); tickA = writtenTicks() - 2;
            evidence.addProperty("sampleTickPolicy", "Two committed ticks inside each 25-tick stable window, before the next fixture mutation");
            evidence.add("recordedClientA", capturedA); evidence.addProperty("tickA", tickA);
            server(() -> {
                if (!serverOriginal.equals(ConstructionMovingJourney.savedSnapshotAt(world(), center))) throw new IllegalStateException("Recording body changed authoritative fixture data");
                pin.remove();
                try {
                    Class.forName("dev.simulated_team.simulated.util.SimAssemblyHelper")
                            .getMethod("disassembleSubLevel", net.minecraft.world.level.Level.class, SubLevel.class, BlockPos.class, BlockPos.class, Rotation.class, boolean.class)
                            .invoke(null, world(), body, center, AT, Rotation.NONE, false);
                } catch (ReflectiveOperationException e) { throw new IllegalStateException("Native recorded-body landing", e); }
                return null;
            }); advance(4); return null;
        }
        if (phase == 4) {
            if (clientBody() != null || !server(() -> SubLevelContainer.getContainer(world()).getAllSubLevels().isEmpty())) return null;
            server(() -> {
                if (!serverOriginal.equals(ConstructionMovingJourney.savedSnapshot(world()))) throw new IllegalStateException("Recorded fixture landing changed data");
                ConstructionMovingJourney.retireSavedFixture(world(), actor()); actor().getInventory().clearContent(); return null;
            }); since = writtenTicks(); advance(5); return null;
        }
        if (phase == 5) {
            if (writtenTicks() - since < 25 || clientBody() != null || !clientStationEmpty()) return null;
            tickB = writtenTicks() - 2; evidence.addProperty("tickB", tickB);
            if (flashback.getField("RECORDER").get(null) != recorder) throw new IllegalStateException("Native recorder ownership changed");
            // The existing native recorder witness uses this exact owned detachment/finish route.
            flashback.getField("RECORDER").set(null, null);
            recorder.getClass().getMethod("endTick", boolean.class).invoke(recorder, true);
            recording = (Path) recorder.getClass().getMethod("finish").invoke(recorder);
            if (!recording.toRealPath().startsWith(mc.gameDirectory.toPath().toRealPath())) throw new IllegalStateException("Recorder output escaped owned bench");
            archive = output.resolve("construction-native-replay.zip");
            if (Files.exists(archive)) throw new IllegalStateException("Native replay export destination already exists");
            Class.forName("dev.flashbackfix.compat.ReplayExportCompat").getMethod("exportAsync", Path.class, Path.class, String.class)
                    .invoke(null, recording, archive, "Construction7 native capture");
            advance(6); return null;
        }
        if (phase == 6) {
            if (Thread.getAllStackTraces().keySet().stream().anyMatch(t -> t.isAlive() && t.getName().equals("Flashback Replay Export"))) return null;
            if (!Files.isRegularFile(archive) || Files.size(archive) > 64L * 1024 * 1024) throw new IllegalStateException("Native replay export missing or oversized");
            try (var zip = new java.util.zip.ZipFile(archive.toFile())) {
                if (zip.getEntry("metadata.json") == null) throw new IllegalStateException("Native export metadata missing");
                evidence.addProperty("nativeExportEntries", zip.size());
            }
            evidence.addProperty("archive", output.relativize(archive).toString());
            evidence.addProperty("archiveSha256", java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(archive))));
            mc.setScreen(new PauseScreen(true)); advance(7); return null;
        }
        if (phase == 7) {
            if (!(mc.screen instanceof PauseScreen)) return null;
            var f = PauseScreen.class.getDeclaredField("disconnectButton"); f.setAccessible(true);
            if (!(f.get(mc.screen) instanceof Button b) || !b.active || !b.visible) return null;
            advance(8); busy = true; try { b.onPress(); } finally { busy = false; } return null;
        }
        if (phase == 8) {
            if (!(mc.screen instanceof TitleScreen) || mc.level != null || mc.getSingleplayerServer() != null) return null;
            if (!originalServer.isShutdown()) throw new IllegalStateException("Owned recording server still alive at Title");
            advance(9); busy = true;
            try { flashback.getMethod("openReplayWorld", Path.class).invoke(null, archive); } finally { busy = false; } return null;
        }
        if (phase == 9) {
            replayServer = flashback.getMethod("getReplayServer").invoke(null);
            if (replayServer == null || mc.level == null || mc.player == null || mc.screen != null) return null;
            replayServer.getClass().getField("replayPaused").setBoolean(replayServer, true);
            evidence.addProperty("nativeReplayTotalTicks", replayServer.getClass().getMethod("getTotalReplayTicks").invoke(replayServer).toString());
            nextSeek = 0; replayViewerId = mc.player.getUUID(); seek(tickA); advance(10); return null;
        }
        if (phase == 10) {
            int target = nextSeek == 1 ? tickB : tickA;
            int actual = (int) replayServer.getClass().getMethod("getReplayTick").invoke(replayServer);
            if (actual != target || replayServer.getClass().getField("isProcessingSnapshot").getBoolean(replayServer) || waited < 15) return null;
            if (consumerMode) {
                if (processed == null) processed = ((net.minecraft.server.MinecraftServer) replayServer).submit(() -> processedBarrier(target));
                if (!processed.isDone()) return null;
                processedWitness = processed.join();
                evidence.add("lastServerProcessed", processedWitness.deepCopy());
                if (!processedWitness.get("ready").getAsBoolean()) { processed = null; return null; }
                if (!consumer.acknowledged(barrierId) || mc.level == null || mc.screen != null || mc.getOverlay() != null) return null;
                var deferred = Class.forName("dev.flashbackfix.compat.SableCompat").getDeclaredField("DEFERRED_REPLAY_MOVEMENTS"); deferred.setAccessible(true);
                int deferredCount = ((java.util.Deque<?>) deferred.get(null)).size(); evidence.addProperty("nativeDeferredMovementCount", deferredCount);
                if (deferredCount != 0) return null;
                var nativeLevel = ((net.minecraft.server.MinecraftServer) replayServer).getLevel(mc.level.dimension());
                if (nativeLevel == null) return null;
                consumer.enroll(mc.level, nativeLevel);
            }
            JsonObject observed;
            if (nextSeek == 1) {
                if (clientBody() != null || !clientStationEmpty()) return null;
                observed = new JsonObject(); observed.addProperty("bodyAbsent", true); observed.addProperty("stationEmpty", true);
            } else {
                if (clientBody() == null) return null;
                observed = clientSample();
                if (!observed.get("data").equals(capturedA.get("data"))) throw new IllegalStateException("Native recorded seek reconstructed different client-visible materials/cells: " + observed);
                var expected = capturedA.getAsJsonArray("position"); var position = observed.getAsJsonArray("position"); double distance = 0;
                for (int i = 0; i < 3; i++) distance += Math.pow(expected.get(i).getAsDouble() - position.get(i).getAsDouble(), 2);
                if (Math.sqrt(distance) > .05) throw new IllegalStateException("Native recorded body pose differs after seek");
                var a = capturedA.getAsJsonArray("orientation"); var b = observed.getAsJsonArray("orientation"); double dot = 0;
                for (int i = 0; i < 4; i++) dot += a.get(i).getAsDouble() * b.get(i).getAsDouble();
                if (Math.abs(dot) < .9999) throw new IllegalStateException("Native recorded body orientation differs after seek");
                observed.addProperty("orientationAbsDot", Math.abs(dot)); observed.addProperty("positionError", Math.sqrt(distance));
                if (!consumerMode && nextSeek == 0) {
                    mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, clientBody().logicalPose().transformPosition(clientBody().getPlot().getCenterBlock().getCenter()));
                    if (!ConstructionSurfaceProbe.capture(mc, output.resolve("construction-replay-a.jpg"))) return null;
                }
            }
            if (consumerMode) {
                if (!cameraArmed || cameraLevel != mc.level) {
                    if (mc.player.position().distanceToSqr(new net.minecraft.world.phys.Vec3(12.5, 86, 6.5)) > .0025) return null;
                    mc.setCameraEntity(mc.player);
                    var sourcePosition = capturedA.getAsJsonArray("position");
                    var targetPoint = new net.minecraft.world.phys.Vec3(sourcePosition.get(0).getAsDouble(), sourcePosition.get(1).getAsDouble(), sourcePosition.get(2).getAsDouble());
                    mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, targetPoint);
                    cameraFrame = consumer.worldFrames(); cameraArmed = true; cameraLevel = mc.level; frameCaptured = false;
                }
                var dh = consumer.snapshot(); evidence.add("lastNativeDh", dh.deepCopy());
                if (requireDh && (!dh.get("currentNativeLevelMapped").getAsBoolean() || !dh.get("nativeLevelRendererStarted").getAsBoolean()
                        || dh.get("currentNativeUploadedVertices").getAsLong() <= 0 || dh.get("currentDhOpaqueRenderEntries").getAsLong() <= 0)) return null;
                if (requireDh && dh.get("nativeRendererExceptionLatch").getAsBoolean()) throw new IllegalStateException("Native DH renderer exception latch set");
                if (!frameCaptured) return null;
                observed.add("nativeProcessedBarrier", processedWitness.deepCopy()); observed.addProperty("originalClientPingReturnedOnMinecraftThread", true);
                observed.addProperty("renderFramesAfterCamera", consumer.worldFrames() - cameraFrame); observed.add("nativeDh", dh);
                var camera = mc.getCameraEntity(); var cameraFacts = new JsonObject();
                cameraFacts.addProperty("isOwnViewer", camera == mc.player); cameraFacts.addProperty("uuid", camera == null ? "none" : camera.getUUID().toString());
                cameraFacts.addProperty("position", camera == null ? "none" : camera.position().toString()); observed.add("actualCamera", cameraFacts);
            }
            observed.addProperty("nativeReplayTick", actual);
            observed.addProperty("nativeSnapshotGeneration", Class.forName("dev.flashbackfix.compat.SableCompat").getMethod("receivedReplaySnapshotGeneration").invoke(null).toString());
            evidence.add("seek" + nextSeek, observed);
            if (++nextSeek < 3) { seek(nextSeek == 1 ? tickB : tickA); waited = 0; return null; }
            mc.setScreen(new PauseScreen(true)); advance(11); return null;
        }
        if (phase == 11) {
            if (!(mc.screen instanceof PauseScreen)) return null;
            var f = PauseScreen.class.getDeclaredField("disconnectButton"); f.setAccessible(true);
            if (!(f.get(mc.screen) instanceof Button b) || !b.active || !b.visible) return null;
            advance(12); busy = true; try { b.onPress(); } finally { busy = false; } return null;
        }
        if (phase == 12) {
            if (!(mc.screen instanceof TitleScreen) || mc.level != null || mc.getSingleplayerServer() != null) return null;
            if ((boolean) flashback.getMethod("isInReplay").invoke(null)) return null;
            if (consumerMode) {
                evidence.add("nativeDhBeforeRetirementBarrier", consumer.snapshot());
                if (!consumer.retired()) return null;
                evidence.add("nativeDhAtTitle", consumer.snapshot()); evidence.addProperty("nativeObservedGpuRetired", true); consumer.finish();
            }
            advance(13); busy = true;
            try { mc.createWorldOpenFlows().openWorld("construction-review", () -> { throw new IllegalStateException("Owned construction world failed to reopen"); }); } finally { busy = false; } return null;
        }
        if (phase == 13) {
            if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null || mc.screen != null) return null;
            if (mc.getSingleplayerServer() == originalServer || !mc.player.getUUID().equals(actorId) || !clientStationEmpty()
                    || !SubLevelContainer.getContainer(mc.level).getAllSubLevels().isEmpty() || flashback.getField("RECORDER").get(null) != null)
                throw new IllegalStateException("Native post-replay owned-world restoration changed identity or retained state");
            var checks = new JsonObject();
            for (String key : java.util.List.of("native_replay_seek_a_b_a", "client_visible_material_cell_pose_identity", "native_replay_lifetime_and_same_world_rejoin")) checks.addProperty(key, true);
            if (!consumerMode) checks.addProperty("original_recorder_and_export", true);
            else {
                for (String key : java.util.List.of("qualified_existing_archive_identity", "processed_seek_and_native_client_barriers", "actual_world_render_frames", "native_observed_gpu_retirement")) checks.addProperty(key, true);
                if (requireDh) checks.addProperty("native_dh_current_levels_and_uploads", true);
            }
            return checks;
        }
        throw new IllegalStateException("Unknown native replay phase");
    }

    private void seek(int tick) throws Exception {
        if (consumerMode) {
            barrierId = 0x50000000 | (output.getFileName().toString().hashCode() & 0x0ffffff0) | nextSeek;
            consumer.expectPing((net.minecraft.server.MinecraftServer) replayServer, barrierId);
            processed = null; processedWitness = null; cameraArmed = false; frameCaptured = false;
        }
        replayServer.getClass().getMethod("goToReplayTick", int.class).invoke(replayServer, tick);
    }
    private JsonObject processedBarrier(int desired) {
        try {
            access.check(); var o = new JsonObject();
            var field = replayServer.getClass().getDeclaredField("currentTick"); field.setAccessible(true);
            int current = field.getInt(replayServer), target = (int) replayServer.getClass().getMethod("getReplayTick").invoke(replayServer);
            int pending = (int) replayServer.getClass().getMethod("jumpToTick").invoke(replayServer);
            boolean snapshot = replayServer.getClass().getField("isProcessingSnapshot").getBoolean(replayServer), fast = replayServer.getClass().getField("fastForwarding").getBoolean(replayServer);
            o.addProperty("requestedTick", desired); o.addProperty("processedCurrentTick", current); o.addProperty("nativeTargetTick", target);
            o.addProperty("pendingJump", pending); o.addProperty("snapshotProcessing", snapshot); o.addProperty("fastForwarding", fast);
            boolean ready = current == desired && target == desired && pending == -1 && !snapshot && !fast; o.addProperty("ready", ready);
            if (ready) {
                var viewer = ((net.minecraft.server.MinecraftServer) replayServer).getPlayerList().getPlayer(replayViewerId);
                if (viewer == null) throw new IllegalStateException("Matching native replay viewer unavailable for ping");
                var viewers = (java.util.Collection<?>) replayServer.getClass().getMethod("getReplayViewers").invoke(replayServer);
                if (!viewers.contains(viewer)) throw new IllegalStateException("Camera target is not the original replay viewer");
                viewer.setCamera(viewer);
                viewer.teleportTo(viewer.serverLevel(), 12.5, 86, 6.5, 135, 30);
                var at = capturedA.getAsJsonArray("position");
                viewer.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new net.minecraft.world.phys.Vec3(at.get(0).getAsDouble(), at.get(1).getAsDouble(), at.get(2).getAsDouble()));
                o.addProperty("nativeViewerCameraSelected", true); o.addProperty("nativeViewerUuid", viewer.getUUID().toString());
                o.addProperty("nativeViewerClass", viewer.getClass().getName()); o.addProperty("nativeViewerPosition", viewer.position().toString());
                viewer.connection.send(new net.minecraft.network.protocol.common.ClientboundPingPacket(barrierId)); o.addProperty("nativePing", barrierId);
            }
            return o;
        } catch (Exception failure) { throw new IllegalStateException("Original replay processed/client barrier", failure); }
    }
    private int writtenTicks() throws Exception { var f = recorder.getClass().getDeclaredField("writtenTicks"); f.setAccessible(true); return f.getInt(recorder); }
    private void advance(int value) { phase = value; waited = 0; }
    private SubLevel clientBody() { return mc.level == null ? null : SubLevelContainer.getContainer(mc.level).getAllSubLevels().stream().filter(s -> s.getUniqueId().equals(fixtureId)).findFirst().orElse(null); }
    private JsonObject clientSample() {
        var found = clientBody(); if (found == null) throw new IllegalStateException("Native recorded body unavailable");
        var sample = new JsonObject(); sample.addProperty("uuid", found.getUniqueId().toString());
        sample.add("data", ConstructionMovingJourney.clientSnapshotAt(mc.level, found.getPlot().getCenterBlock()));
        var at = found.logicalPose().transformPosition(found.getPlot().getCenterBlock().getCenter());
        var position = new JsonArray(); position.add(at.x); position.add(at.y); position.add(at.z); sample.add("position", position);
        var q = found.logicalPose().orientation(); var orientation = new JsonArray(); orientation.add(q.x()); orientation.add(q.y()); orientation.add(q.z()); orientation.add(q.w()); sample.add("orientation", orientation); return sample;
    }
    private boolean clientStationEmpty() {
        for (var p : ConstructionMovingJourney.fixturePositions(true)) {
            var cell = dev.tazer.offgrid.world.Cells.get(mc.level, p);
            if (!mc.level.getBlockState(p).isAir() || mc.level.getBlockEntity(p) != null || cell != null && !cell.isEmpty()) return false;
        }
        return true;
    }
    private void pin() {
        var at = body.logicalPose().transformPosition(center.getCenter());
        pin = pipeline().addConstraint(body, null, new FixedConstraintConfiguration(new Vector3d(center.getX()+.5,center.getY()+.5,center.getZ()+.5),
                new Vector3d(at.x,at.y,at.z), new Quaterniond(body.logicalPose().orientation()).conjugate()));
    }
    private dev.ryanhcode.sable.api.physics.PhysicsPipeline pipeline() { return SubLevelContainer.getContainer(world()).physicsSystem().getPipeline(); }
    private net.minecraft.server.level.ServerLevel world() { return originalServer.overworld(); }
    private net.minecraft.server.level.ServerPlayer actor() { return originalServer.getPlayerList().getPlayer(actorId); }
    private <T> T server(Supplier<T> action) throws Exception {
        access.check(); return originalServer.submit(() -> { try { access.check(); } catch (Exception e) { throw new IllegalStateException(e); } return action.get(); }).get(10, TimeUnit.SECONDS);
    }
}
