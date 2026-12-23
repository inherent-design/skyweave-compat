/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import java.util.ArrayDeque;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.Set;
import java.util.HashSet;
import net.minecraft.world.level.ChunkPos;
import static design.inherent.skyweaveprison.PrisonChunkRequest.Readiness.*;
import net.minecraft.server.level.ChunkResult;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PrisonChunkRequestTest {
    @Test void onlyPersonalColdPreparationGetsTheMeasuredLongerWindow() {
        assertEquals(600,PrisonChunkRequest.preparationTicks(true,false));
        assertEquals(100,PrisonChunkRequest.preparationTicks(true,true));
        assertEquals(100,PrisonChunkRequest.preparationTicks(false,false));
        assertEquals(100,PrisonChunkRequest.preparationTicks(false,true));
    }

    @Test void onlySingleChunkIslandReturnsRetainOneRing() {
        assertEquals(1,PrisonChunkRequest.radius(true,1));
        for (int count=1;count<=4;count++) {
            assertEquals(2,PrisonChunkRequest.radius(false,count));
            if (count>1) assertEquals(2,PrisonChunkRequest.radius(true,count));
        }
        assertThrows(IllegalArgumentException.class,()->PrisonChunkRequest.radius(true,0));
        assertThrows(IllegalArgumentException.class,()->PrisonChunkRequest.radius(false,5));
    }

    @Test void crossingRequiresAllVisibleChunksAndTheirOwnSavedEntities() {
        var center=new ChunkPos(-70,-86);
        var footprint=Set.of(center,new ChunkPos(-69,-86),new ChunkPos(-70,-85),new ChunkPos(-69,-85));
        var request=new CompletableFuture<Void>();
        var visible=new HashSet<ChunkPos>();
        var entities=new HashSet<Long>();
        assertEquals(LOADING,PrisonChunkRequest.readiness(request,footprint,
                c->fail("terrain before completion"),k->fail("entities before completion")));
        request.complete(null);
        visible.add(center);
        assertEquals(TERRAIN,PrisonChunkRequest.readiness(request,footprint,
                visible::contains,k->fail("entity read before visible footprint")));
        visible.addAll(footprint);
        entities.add(center.toLong());
        assertEquals(ENTITIES,PrisonChunkRequest.readiness(request,footprint,visible::contains,entities::contains));
        for (var c:footprint) entities.add(c.toLong());
        assertEquals(READY,PrisonChunkRequest.readiness(request,footprint,visible::contains,entities::contains));
        for (var c:footprint) {
            entities.remove(c.toLong());
            assertEquals(ENTITIES,PrisonChunkRequest.readiness(request,footprint,visible::contains,entities::contains));
            entities.add(c.toLong());
        }
        visible.remove(center);
        assertEquals(TERRAIN,PrisonChunkRequest.readiness(request,footprint,visible::contains,entities::contains));
    }

    @Test void aNewTicketCannotUseTheCentersReadiness() {
        var old=new ChunkPos(-70,-86);
        var next=new ChunkPos(-66,-82);
        var ready=CompletableFuture.completedFuture(null);
        assertEquals(READY,PrisonChunkRequest.readiness(ready,Set.of(old),c->true,key->key==old.toLong()));
        assertEquals(ENTITIES,PrisonChunkRequest.readiness(ready,Set.of(next),c->true,key->key==old.toLong()));
        assertEquals(FAILED,PrisonChunkRequest.readiness(ready,Set.of(),c->true,key->true));
        var failed=CompletableFuture.failedFuture(new IllegalStateException("missing"));
        assertEquals(FAILED,PrisonChunkRequest.readiness(failed,Set.of(old),c->fail(),key->fail()));
    }

    @Test void requestSamplesSeparateWorkerDispatchFromTheNativeFuture() {
        var progress=new PrisonChunkRequest.Progress();
        var queued=new ArrayDeque<Runnable>();
        var nativeLoad=new CompletableFuture<ChunkResult<String>>();
        var future=PrisonChunkRequest.submit(queued::add,()->false,()->true,()->{
            assertEquals("dispatching",progress.snapshot().phase());
            return nativeLoad;
        },progress);
        assertEquals(new PrisonChunkRequest.Sample("queued",-1,-1,-1),progress.snapshot());
        queued.remove().run();
        var pending=progress.snapshot();
        assertEquals("native",pending.phase());
        assertTrue(pending.started()>=0 && pending.returned()>=pending.started() && pending.settled()==-1);
        assertFalse(future.isDone());
        nativeLoad.complete(ChunkResult.of("chunk"));
        assertTrue(future.isDone());
        var done=progress.snapshot();
        assertEquals("full",done.phase());
        assertTrue(done.settled()>=done.returned());
        assertEquals("native",pending.phase());

        var cancelled=new PrisonChunkRequest.Progress();
        var retired=PrisonChunkRequest.<String>submit(Runnable::run,()->false,()->false,()->fail(),cancelled);
        assertTrue(retired.isCompletedExceptionally());
        assertEquals("failed",cancelled.snapshot().phase());
        assertEquals(-1,cancelled.snapshot().started());
        assertEquals(-1,cancelled.snapshot().returned());
    }

    @Test void dispatchReturnsBeforeNativeCompletionAndRequestsExactlyOnce() {
        var queued = new ArrayDeque<Runnable>();
        var calls = new AtomicInteger();
        var nativeLoad = new CompletableFuture<ChunkResult<String>>();
        var load = PrisonChunkRequest.submit(queued::add, () -> false, () -> true, () -> {
            calls.incrementAndGet();
            return nativeLoad;
        });
        assertEquals(0, calls.get());
        assertEquals(1, queued.size());
        queued.remove().run();
        assertEquals(1, calls.get());
        assertFalse(load.isDone());
        assertTrue(queued.isEmpty());
        nativeLoad.complete(ChunkResult.of("ready"));
        assertTrue(load.isDone());
        assertFalse(load.isCompletedExceptionally());
        assertEquals(1, calls.get());
    }

    @Test void retiredBeforeDispatchOrInlineServerExecutionCannotRequestTerrain() {
        var queued = new ArrayDeque<Runnable>();
        var active = new AtomicBoolean(true);
        var calls = new AtomicInteger();
        var request = (java.util.function.Supplier<CompletableFuture<ChunkResult<String>>>) () -> {
            calls.incrementAndGet();
            return CompletableFuture.completedFuture(ChunkResult.of("unexpected"));
        };
        var retired = PrisonChunkRequest.submit(queued::add, () -> false, active::get, request);
        active.set(false);
        queued.remove().run();
        assertTrue(retired.isCompletedExceptionally());
        var inline = PrisonChunkRequest.submit(Runnable::run, () -> true, () -> true, request);
        assertTrue(inline.isCompletedExceptionally());
        assertEquals(0, calls.get());
    }

    @Test void nativeFailureAndMissingResultCannotGrantReadiness() {
        var missing = PrisonChunkRequest.submit(Runnable::run, () -> false, () -> true,
                () -> CompletableFuture.completedFuture(null));
        assertTrue(missing.isCompletedExceptionally());
        var rejected = PrisonChunkRequest.submit(Runnable::run, () -> false, () -> true,
                () -> CompletableFuture.completedFuture(ChunkResult.error("unloaded")));
        var failure = assertThrows(CompletionException.class, rejected::join);
        assertTrue(failure.getCause().getMessage().contains("unloaded"));
        var thrown = PrisonChunkRequest.submit(Runnable::run, () -> false, () -> true,
                () -> CompletableFuture.failedFuture(new IllegalStateException("generation")));
        assertTrue(thrown.isCompletedExceptionally());
    }

    @Test void cancelledObserverCannotCancelNativeWorkOrResumeOnLateCompletion() {
        var nativeLoad = new CompletableFuture<ChunkResult<String>>();
        var load = PrisonChunkRequest.submit(Runnable::run, () -> false, () -> true, () -> nativeLoad);
        var completed = new AtomicBoolean();
        load.thenRun(() -> completed.set(true));
        assertTrue(load.cancel(false));
        assertFalse(nativeLoad.isDone());
        nativeLoad.complete(ChunkResult.of("late"));
        assertTrue(load.isCancelled());
        assertFalse(completed.get());
    }
}
