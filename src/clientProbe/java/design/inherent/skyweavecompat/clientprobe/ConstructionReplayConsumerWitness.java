package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import com.seibel.distanthorizons.common.wrappers.world.ServerLevelWrapper_neoforge;
import com.seibel.distanthorizons.core.api.internal.SharedApi;
import com.seibel.distanthorizons.core.dataObjects.render.bufferBuilding.LodBufferContainer;
import com.seibel.distanthorizons.core.level.IDhClientLevel;
import com.seibel.distanthorizons.core.world.DhClientServerWorld;
import java.util.IdentityHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/** Read-only native acknowledgements, render entries and uploaded-buffer lifetime for one archive reader. */
public final class ConstructionReplayConsumerWitness {
    private static volatile ConstructionReplayConsumerWitness active;
    private final ClientDhGpuResources gpu = new ClientDhGpuResources();
    private final IdentityHashMap<ServerLevel, Integer> epochs = new IdentityHashMap<>();
    private final AtomicInteger pending = new AtomicInteger(), uploads = new AtomicInteger();
    private final AtomicLong vertices = new AtomicLong();
    private final java.util.concurrent.ConcurrentHashMap<Integer, AtomicLong> verticesByEpoch = new java.util.concurrent.ConcurrentHashMap<>(), opaqueByEpoch = new java.util.concurrent.ConcurrentHashMap<>();
    private final AtomicInteger failedUploads = new AtomicInteger(), cancelledUploads = new AtomicInteger();
    private volatile String lastNativeUploadFailure;
    private volatile String error;
    private MinecraftServer server;
    private ServerLevel serverLevel;
    private ClientLevel clientLevel;
    private int ping, acknowledged, epoch;
    private long worldFrames, opaqueFrames, transparentFrames;

    ConstructionReplayConsumerWitness() {
        if (active != null) throw new IllegalStateException("A replay consumer witness already owns the scope");
        active = this;
    }

    synchronized void expectPing(MinecraftServer owner, int id) { server = owner; ping = id; acknowledged = 0; }
    synchronized boolean acknowledged(int id) { return id == ping && acknowledged == id; }
    public static void pingReturned(int id) {
        var a = active; var mc = Minecraft.getInstance();
        if (a != null && mc.isSameThread()) synchronized (a) {
            if (id == a.ping && mc.getSingleplayerServer() == a.server) a.acknowledged = id;
        }
    }

    synchronized void enroll(ClientLevel client, ServerLevel nativeLevel) {
        clientLevel = client; serverLevel = nativeLevel;
        epoch = epochs.computeIfAbsent(nativeLevel, ignored -> epochs.size() + 1);
        if (epochs.size() > 8) throw new IllegalStateException("Native replay level epochs exceeded8");
        gpu.world(epoch, client, SharedApi.getAbstractDhWorld());
    }
    synchronized long worldFrames() { return worldFrames; }
    public static void frame(String name) {
        var a = active; if (a == null) return;
        synchronized (a) {
            if (Minecraft.getInstance().level != a.clientLevel || a.clientLevel == null) return;
            switch (name) {
                case "minecraftWorldRenderEntries" -> a.worldFrames++;
                case "dhOpaqueEntries" -> { a.opaqueFrames++; a.opaqueByEpoch.computeIfAbsent(a.epoch, ignored -> new AtomicLong()).incrementAndGet(); }
                case "dhTransparentEntries" -> a.transparentFrames++;
                default -> { }
            }
        }
    }
    public static void uploaded(IDhClientLevel level, CompletableFuture<LodBufferContainer> future) {
        var a = active; if (a == null || future == null) return;
        final int selectedEpoch;
        synchronized (a) {
            if (a.serverLevel == null || level.getLevelWrapper().getWrappedMcObject() != a.serverLevel) return;
            selectedEpoch = a.epoch;
        }
        a.pending.incrementAndGet();
        future.whenComplete((container, failure) -> {
            try {
                if (failure != null) {
                    a.failedUploads.incrementAndGet();
                    if (failure instanceof java.util.concurrent.CancellationException || failure.getCause() instanceof java.util.concurrent.CancellationException) a.cancelledUploads.incrementAndGet();
                    a.lastNativeUploadFailure = failure.toString(); return;
                }
                if (container == null || !container.buffersUploaded) return;
                long count = 0;
                for (var buffers : new com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiVertexBufferWrapper[][] {
                        container.getVboOpaqueWrappers(), container.getVboTransparentWrappers(), container.getVboWithoutSsaoWrappers() }) {
                    a.gpu.uploaded(selectedEpoch, buffers);
                    if (buffers != null) for (var buffer : buffers) if (buffer != null) count += buffer.getVertexCount();
                }
                if (count > 0) { a.uploads.incrementAndGet(); a.vertices.addAndGet(count); a.verticesByEpoch.computeIfAbsent(selectedEpoch, ignored -> new AtomicLong()).addAndGet(count); }
            } catch (Throwable observerFailure) { a.error = observerFailure.toString(); }
            finally { a.pending.decrementAndGet(); }
        });
    }
    public static void deleted(int id) {
        var a = active; if (a == null) return;
        try { a.gpu.nativeDeleted(id); } catch (Throwable observerFailure) { a.error = observerFailure.toString(); }
    }
    synchronized JsonObject snapshot() {
        if (error != null) throw new IllegalStateException("Replay consumer native observer failed: " + error);
        var result = new JsonObject();
        var world = SharedApi.getAbstractDhWorld();
        var level = serverLevel != null && world instanceof DhClientServerWorld combined
                ? combined.getLevel(ServerLevelWrapper_neoforge.getWrapper(serverLevel)) : null;
        result.addProperty("nativeServerLevel", serverLevel == null ? 0 : System.identityHashCode(serverLevel));
        result.addProperty("nativeDhWorld", world == null ? "none" : world.getClass().getName());
        result.addProperty("currentNativeLevelMapped", level != null);
        result.addProperty("nativeDhRenderingEnabled", com.seibel.distanthorizons.api.DhApi.Delayed.configs.graphics().renderingEnabled().getValue());
        result.addProperty("nativeDhRendererMode", String.valueOf(com.seibel.distanthorizons.api.DhApi.Delayed.configs.graphics().renderingMode().getValue()));
        result.addProperty("nativeLevelRendererStarted", level != null && level.isRendering());
        result.addProperty("worldRenderEntries", worldFrames);
        result.addProperty("dhOpaqueRenderEntries", opaqueFrames);
        result.addProperty("dhTransparentRenderEntries", transparentFrames);
        result.addProperty("completedNativeUploads", uploads.get()); result.addProperty("uploadedNativeVertices", vertices.get());
        result.addProperty("currentNativeUploadedVertices", verticesByEpoch.getOrDefault(epoch, new AtomicLong()).get());
        result.addProperty("currentDhOpaqueRenderEntries", opaqueByEpoch.getOrDefault(epoch, new AtomicLong()).get());
        result.addProperty("failedNativeUploads", failedUploads.get()); result.addProperty("cancelledNativeUploads", cancelledUploads.get());
        if (lastNativeUploadFailure != null) result.addProperty("lastNativeUploadFailure", lastNativeUploadFailure);
        try {
            var field = com.seibel.distanthorizons.core.api.internal.ClientApi.class.getDeclaredField("rendererDisabledBecauseOfExceptions"); field.setAccessible(true);
            result.addProperty("nativeRendererExceptionLatch", field.getBoolean(com.seibel.distanthorizons.core.api.internal.ClientApi.INSTANCE));
        } catch (ReflectiveOperationException failure) { throw new IllegalStateException("Native DH exception-latch observer unavailable", failure); }
        result.addProperty("pendingNativeUploads", pending.get()); result.add("nativeGpuGenerations", gpu.snapshot());
        result.addProperty("scope", "Native render entries and uploaded VBOs, not every final draw or total GPU-memory accounting");
        return result;
    }
    synchronized boolean retired() {
        if (pending.get() != 0 || SharedApi.getAbstractDhWorld() != null) return false;
        if (uploads.get() > 0) for (var id : epochs.values()) {
            var stats = gpu.snapshot().getAsJsonObject("epochs").getAsJsonObject(String.valueOf(id));
            if (stats != null && stats.get("observedUploadedVboGenerations").getAsInt() > 0 && !gpu.retired(id)) return false;
        }
        return true;
    }
    synchronized void finish() {
        if (pending.get() != 0) throw new IllegalStateException("Native replay uploads not settled before witness release");
        if (active == this) active = null;
        server = null; serverLevel = null; clientLevel = null; epochs.clear();
    }
}
