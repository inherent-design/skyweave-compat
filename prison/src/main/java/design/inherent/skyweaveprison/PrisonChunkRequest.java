/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.LongPredicate;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Request one retained destination. The caller owns its ticket, deadline,
 * server-thread visibility check and all decisions about the player. */
public final class PrisonChunkRequest {
    private PrisonChunkRequest() {}
    /** One absolute budget for a personal cold preparation, not per search area.
     * Measured first terrain work can exceed the short warm/operator window. */
    static int preparationTicks(boolean personal,boolean loaded) {
        return personal && !loaded ? 600 : 100;
    }


    // A single-chunk personal return needs the neighboring ring for
    // collision queries, but never requests entity simulation. Keep the
    // existing two rings for wider bodies, fixed nodes and operator travel.
    static int radius(boolean islandReturn,int footprint) {
        if (footprint<1 || footprint>4) throw new IllegalArgumentException("Invalid arrival footprint");
        return islandReturn && footprint==1 ? 1 : 2;
    }

    enum Readiness {
        LOADING("loading"), FAILED("failed"), TERRAIN("awaiting-visible-chunk"),
        ENTITIES("awaiting-entities"), READY("ready");

        final String diagnostic;
        Readiness(String diagnostic) { this.diagnostic=diagnostic; }
    }

    /** The terrain future and the entity store have independent lifecycles.
     * Poll only existing state for the current ticket footprint. */
    static Readiness readiness(CompletableFuture<?> request, Set<ChunkPos> chunks,
                               Predicate<ChunkPos> visible, LongPredicate entitiesLoaded) {
        if (request==null || !request.isDone()) return Readiness.LOADING;
        if (request.isCompletedExceptionally() || chunks.isEmpty()) return Readiness.FAILED;
        for (var chunk:chunks) if (!visible.test(chunk)) return Readiness.TERRAIN;
        for (var chunk:chunks) if (!entitiesLoaded.test(chunk.toLong())) return Readiness.ENTITIES;
        return Readiness.READY;
    }

    /** Observations only. Times are elapsed since dispatch was queued. The
     * request future, visibility and entity store remain the readiness gates. */
    public record Sample(String phase,long started,long returned,long settled) {}

    static final class Progress {
        private final long queued=System.nanoTime();
        private volatile Sample last=new Sample("queued",-1,-1,-1);
        Sample snapshot() { return last; }

        private void start() {
            last=new Sample("dispatching",System.nanoTime()-queued,-1,-1);
        }
        private void returned() {
            last=new Sample("native",last.started(),System.nanoTime()-queued,-1);
        }
        private void settle(Throwable error) {
            last=new Sample(error==null ? "full" : "failed",last.started(),last.returned(),System.nanoTime()-queued);
        }
    }

    public static CompletableFuture<Void> full(ServerLevel level, ChunkPos pos,
                                                Executor worker, BooleanSupplier active) {
        return full(level,pos,worker,active,new Progress());
    }

    static CompletableFuture<Void> full(ServerLevel level,ChunkPos pos,Executor worker,
                                        BooleanSupplier active,Progress progress) {
        var server = level.getServer();
        var cache = level.getChunkSource();
        return submit(worker, server::isSameThread, active,
                () -> cache.getChunkFuture(pos.x, pos.z, ChunkStatus.FULL, true),progress);
    }

    // The native main-thread branch can managed-block. Only dispatch the
    // request from a worker. Never wait for terrain there or on a server tick.
    static <T> CompletableFuture<Void> submit(Executor worker, BooleanSupplier onServer,
                                               BooleanSupplier active,
                                               Supplier<CompletableFuture<ChunkResult<T>>> request) {
        return submit(worker,onServer,active,request,new Progress());
    }

    static <T> CompletableFuture<Void> submit(Executor worker,BooleanSupplier onServer,BooleanSupplier active,
                                               Supplier<CompletableFuture<ChunkResult<T>>> request,Progress progress) {
        return CompletableFuture.supplyAsync(() -> {
            if (onServer.getAsBoolean()) throw new IllegalStateException("Chunk request on server thread");
            if (!active.getAsBoolean()) throw new CancellationException("Retired chunk request");
            progress.start();
            var nativeLoad=request.get();
            progress.returned();
            return nativeLoad;
        }, worker).thenCompose(future -> future).thenAccept(result -> {
            if (result == null || !result.isSuccess() || result.orElse(null) == null)
                throw new IllegalStateException("Destination chunk unavailable" +
                        (result == null ? "" : ": " + result.getError()));
        }).whenComplete((ignored,error)->progress.settle(error));
    }
}
