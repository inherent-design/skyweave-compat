/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** One server-thread queue per player. Only the current cell cursor moves to
 * the metadata worker, which never receives a player, level or ledger. */
public final class VisitObservations {
    private record Observation(VisitSweep sweep, MainIslands.Cursor cursor) {
        Batch read() {
            int before=cursor.consumed();
            long start=System.nanoTime();
            var selected=cursor.read(16).stream()
                    .filter(main -> !sweep.touches(main) || cursor.visited(main,sweep)).toList();
            return new Batch(selected,cursor.consumed()-before,System.nanoTime()-start);
        }
    }
    private record Batch(List<MainIslands.Main> candidates,int cells,long nanos) {}
    public record Metrics(long samples,long repeated,int peakQueue,int pending,long batches,
                          long cells,long candidates,long hits,long maxBatchNanos,long refused) {}

    private final Deque<Observation> queue=new ArrayDeque<>();
    private VisitSweep.Position last;
    private VisitPolicy policy=VisitPolicy.OFF;
    private CompletableFuture<Batch> batch;
    private long samples,repeated,batches,cells,candidates,hits,maxBatchNanos,refused;
    private int peak;

    public Metrics metrics() {
        return new Metrics(samples,repeated,peak,queue.size(),batches,cells,candidates,hits,maxBatchNanos,refused);
    }

    public void interrupt() { last=null; }

    public void configure(VisitPolicy next) {
        if (policy.equals(next)) return;
        policy=Objects.requireNonNull(next);
        last=null;
        if (batch!=null) batch.cancel(false);
        batch=null;
        queue.clear();
    }

    public void sample(MainIslands source,VisitSweep.Position now) {
        if (!policy.enabled()) return;
        // Bounds and provider are fixed for the world. The previous sweep
        // already includes this endpoint, even while its batches are pending.
        if (now.equals(last)) { repeated++; return; }
        var sweep=VisitSweep.sample(policy,last,now);
        last=null;
        if (queue.size()>=8) {
            refused++;
            throw new IllegalStateException("Island visit queue full");
        }
        queue.addLast(new Observation(sweep,sweep.query(source)));
        last=now;
        samples++;
        peak=Math.max(peak,queue.size());
    }

    public void advance(Executor reader,Consumer<MainIslands.Main> credit) {
        advanceValidated(reader,main->{credit.accept(main);return true;});
    }

    /** Reject a stale result without recording a hit or suppressing a
     * stationary retry. Other valid candidates in this batch still count. */
    public void advanceValidated(Executor reader,Predicate<MainIslands.Main> credit) {
        if (batch!=null) {
            if (!batch.isDone()) return;
            var completed=batch;
            batch=null;
            var job=queue.getFirst();
            try {
                var result=completed.join();
                batches++;
                cells+=result.cells;
                maxBatchNanos=Math.max(maxBatchNanos,result.nanos);
                candidates+=result.candidates.size();
                for (var main:result.candidates) if (job.sweep.touches(main)) {
                    if(credit.test(main))hits++;
                    else last=null;
                }
            } catch (RuntimeException error) {
                queue.removeFirst();
                last=null;
                throw error;
            }
            if (job.cursor.done()) queue.removeFirst();
        }
        if (!queue.isEmpty()) batch=CompletableFuture.supplyAsync(queue.getFirst()::read,reader);
    }
}
