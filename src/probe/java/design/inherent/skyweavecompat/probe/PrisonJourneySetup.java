/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.probe.mixin.spatial.JourneyChunkView;
import design.inherent.skyweaveprison.PrisonChunkRequest;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/** One temporary region ticket for the two writer setup heights. No future
 * waits, synchronous chunk requests, persistent forcing or travel tickets. */
final class PrisonJourneySetup implements AutoCloseable {
    static final int LIMIT_TICKS=800;
    private static final TicketType<UUID> TICKET=TicketType.create("skyweave_prison_journey_setup",
            UUID::compareTo,LIMIT_TICKS+20);
    private static final int RADIUS=2;
    private final ServerLevel world;
    private final UUID id;
    private final ChunkPos chunk;
    private final BlockPos visit;
    private final JsonObject evidence=new JsonObject();
    private final JsonArray samples=new JsonArray();
    private int consecutive, lastTick;
    private final ExecutorService worker=Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("prison-journey-setup").factory());
    private volatile boolean held;
    private volatile long dispatchedMs=-1, returnedMs=-1;
    private PrisonGenerationWatch generation;
    private long began;
    private CompletableFuture<Void> full;

    PrisonJourneySetup(ServerLevel world,UUID id,BlockPos visit,BlockPos overflight,JsonObject report) {
        this.world=world;
        this.id=id;
        this.visit=visit;
        chunk=new ChunkPos(visit);
        if (visit.getX()!=overflight.getX() || visit.getZ()!=overflight.getZ()
                || overflight.getY()-visit.getY()!=80 || !world.getWorldBorder().isWithinBounds(visit))
            throw new IllegalArgumentException("Expected both setup heights over one main center");
        evidence.addProperty("visit",visit.toShortString());
        evidence.addProperty("overflight",overflight.toShortString());
        evidence.addProperty("chunkX",chunk.x);
        evidence.addProperty("chunkZ",chunk.z);
        evidence.addProperty("radius",RADIUS);
        evidence.addProperty("limitTicks",LIMIT_TICKS);
        evidence.addProperty("released",false);
        evidence.add("samples",samples);
        report.add("setup",evidence);
    }

    void acquire() {
        if (held || evidence.has("requestedAt")) throw new IllegalStateException("Duplicate setup request");
        began=System.nanoTime();
        lastTick=world.getServer().getTickCount();
        evidence.addProperty("requestedAt",lastTick);
        if (Boolean.getBoolean("neighbors.probe.prisonJourney.stageTrace")) {
            generation=new PrisonGenerationWatch(world,chunk,RADIUS,evidence);
            evidence.addProperty("entityRadius",RADIUS);
        }
        held=true;
        world.getChunkSource().addRegionTicket(TICKET,chunk,RADIUS,id);
        evidence.addProperty("request","worker-full");
        full=PrisonChunkRequest.full(world,chunk,task->worker.execute(()->{
            dispatchedMs=elapsedMs();
            try { task.run(); }
            finally { returnedMs=elapsedMs(); }
        }),()->held);
        worker.shutdown();
    }

    private long elapsedMs() {
        return (System.nanoTime()-began)/1_000_000L;
    }

    // Never join or attach callbacks to a holder-owned future. In particular
    // a completed unloaded sentinel isn't a successful promotion.
    private static String state(CompletableFuture<? extends ChunkResult<?>> future) {
        return switch (future.state()) {
            case RUNNING -> "pending";
            case FAILED -> "failed";
            case CANCELLED -> "cancelled";
            case SUCCESS -> {
                var result=future.resultNow();
                yield result!=null && result.isSuccess() && result.orElse(null)!=null
                        ? "available" : "unavailable";
            }
        };
    }

    // A saved chunk status after shutdown cannot establish where generation
    // was during the wait. Inspect the existing center holder on this tick.
    static void observeCenter(JsonObject sample, JourneyChunkView cache, ChunkPos chunk, boolean promotions) {
        var holder=cache.skyweave$journeyHolder(chunk.toLong());
        if (holder==null) {
            sample.addProperty("center","absent");
            return;
        }
        var status=holder.getLatestStatus();
        sample.addProperty("center",status==null ? "unstarted" : status.toString());
        sample.addProperty("ticketLevel",holder.getTicketLevel());
        sample.addProperty("fullStatus",holder.getFullStatus().name());
        if (promotions) {
            sample.addProperty("fullFuture",state(holder.getFullChunkFuture()));
            sample.addProperty("blockFuture",state(holder.getTickingChunkFuture()));
            sample.addProperty("entityFuture",state(holder.getEntityTickingChunkFuture()));
        }
    }

    /** Read the visible cache once per server tick. Check the neighboring
     * ring as well so the connection's position update has room at a seam. */
    boolean ready() {
        int now=world.getServer().getTickCount();
        if (!held || now!=lastTick+1 || samples.size()>=LIMIT_TICKS) throw new IllegalStateException("Invalid setup poll");
        var sample=new JsonObject();
        sample.addProperty("serverTick",now);
        samples.add(sample);
        boolean done=full.isDone();
        long returned=returnedMs, dispatched=dispatchedMs;
        sample.addProperty("elapsedMs",elapsedMs());
        if (dispatched>=0) evidence.addProperty("dispatchedMs",dispatched);
        if (returned>=0) evidence.addProperty("returnedMs",returned);
        String request=dispatched<0 ? "queued" : returned<0 ? "dispatching" : "pending";
        if (done) request=full.isCompletedExceptionally() ? "failed" : "succeeded";
        sample.addProperty("future",request);
        observeCenter(sample,(JourneyChunkView)(Object)world.getChunkSource(),chunk,generation!=null);
        // The same reads form both masks. The extra ring is diagnostic only.
        // Rows run north to south, columns west to east.
        int visibleMask=0,fullMask=0;
        int radius=generation==null ? 1 : RADIUS;
        for (int dz=-radius;dz<=radius;dz++) for (int dx=-radius;dx<=radius;dx++) {
            if (world.getChunkSource().getChunkNow(chunk.x+dx,chunk.z+dz)==null) continue;
            if (Math.abs(dx)<=1 && Math.abs(dz)<=1) visibleMask|=1<<((dz+1)*3+dx+1);
            fullMask|=1<<((dz+2)*5+dx+2);
        }
        if (generation!=null) sample.addProperty("fullMask",fullMask);
        int visible=Integer.bitCount(visibleMask);
        boolean entities=world.areEntitiesLoaded(chunk.toLong());
        boolean ticking=world.isPositionEntityTicking(visit);
        lastTick=now;
        sample.addProperty("visibleMask",visibleMask);
        sample.addProperty("visible",visible);
        sample.addProperty("entitiesLoaded",entities);
        sample.addProperty("entityTicking",ticking);
        sample.addProperty("players",world.getServer().getPlayerCount());
        boolean ready=done && visible==9 && entities && ticking;
        if (generation!=null && (samples.size()==1 || samples.size()%20==0
                || (ready && consecutive==1) || (done && full.isCompletedExceptionally()))) generation.sample(now);
        if (done) full.getNow(null); // Surface a failed result without waiting.
        consecutive=ready ? consecutive+1 : 0;
        return consecutive>=2;
    }

    @Override public void close() {
        if (!held) return;
        held=false;
        try {
            if (generation!=null) generation.close();
            if (full!=null) evidence.addProperty("abandoned",full.cancel(false));
            worker.shutdownNow();
        } finally {
            world.getChunkSource().removeRegionTicket(TICKET,chunk,RADIUS,id);
            evidence.addProperty("released",true);
            evidence.addProperty("releasedAt",world.getServer().getTickCount());
        }
    }
}
