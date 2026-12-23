/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Function;
import java.util.function.Predicate;
import static design.inherent.skyweaveprison.world.LandingColumns.Column;

/** Server-thread cursor for one authorized contact. Cold searches may
 * rank a first ticket using provider metadata. Only live inspections can
 * select a landing, and only an exhausted area can release its ticket. */
public final class LandingSearch {
    public enum Reason { READY, NOT_LOADED, BOUNDS, UNSTABLE, WET, UNSUPPORTED, UNSAFE, MOVING, COLLISION, OCCUPIED, OTHER_ISLAND, FOOTPRINT, OWNERSHIP_PENDING }
    public record Finding(Reason reason,int y) {}
    public enum Step { CONTINUE, PREPARE, FOUND, EXHAUSTED }
    public record Decision(Step step,Column column,int y) {}
    public record Hint(Column column,boolean dry) {}
    public record Prediction(Column column,boolean dry,long queueNanos,long providerNanos,
                             MainIslands.PreviewStep lastStep) {
        public Prediction(Column column,boolean dry,long queueNanos,long providerNanos) {
            this(column,dry,queueNanos,providerNanos,MainIslands.PreviewStep.DISPATCH);
        }
        /** Capture only immutable coordinates and the provider's read-only metadata API.
         * No player, world, search cursor or chunk request crosses this boundary. */
        public static Future<Prediction> submit(Executor worker,MainIslands.Surface surface,
                                                MainIslands.Main owner,Column column,boolean opening) {
            var caller=Thread.currentThread();
            long queued=System.nanoTime();
            var progress=new Progress();
            var task=new PreviewTask(worker,progress,()->{
                if (Thread.currentThread()==caller) throw new IllegalStateException("Inline landing preview");
                long start=System.nanoTime();
                boolean dry=opening ? surface.previewsOpening(owner,column.x(),column.z(),progress)
                        : surface.previewsDry(owner,column.x(),column.z(),progress);
                return new Prediction(column,dry,start-queued,System.nanoTime()-start,progress.latest);
            });
            worker.execute(task);
            return task;
        }
    }

    // A worker can outlive the contact. Give it only its own progress cell,
    // never a callback into the cursor, a player or a subsequent request.
    private static final class Progress implements java.util.function.Consumer<MainIslands.PreviewStep> {
        private volatile MainIslands.PreviewStep latest=MainIslands.PreviewStep.DISPATCH;
        @Override public void accept(MainIslands.PreviewStep step) { latest=step; }
    }

    // Queue the exact future the cursor owns. Cancelling just a dependent
    // future would leave the queued provider call occupying a limited slot.
    private static final class PreviewTask extends FutureTask<Prediction> {
        private final Executor worker;
        private final Progress progress;
        private volatile boolean dispatched;

        PreviewTask(Executor worker,Progress progress,Callable<Prediction> preview) {
            super(preview);
            this.worker=worker;
            this.progress=progress;
        }

        @Override public void run() {
            dispatched=true;
            super.run();
        }

        @Override protected void done() {
            if (isCancelled() && worker instanceof ThreadPoolExecutor pool) pool.remove(this);
        }
    }

    public record Report(int originalSize,int examined,int previews,int chunks,
                         Map<Reason,Integer> original,Map<Reason,Integer> total,List<Column> centers,
                         Column selected,int feetY,int batches,int maxBatchSize,long totalNanos,long maxBatchNanos,
                         List<Hint> priority,Column pending,List<Prediction> predictions,boolean ownershipPending) {}

    private static final int LIMIT=16;
    private static final Decision MORE=new Decision(Step.CONTINUE,null,0);
    private final MainIslands.Main main;
    private final LandingPolicy policy;
    private final Map<Reason,Integer> original=new EnumMap<>(Reason.class),total=new EnumMap<>(Reason.class);
    private final List<Column> centers=new ArrayList<>();
    private final Column home;
    private final List<Column> samples;
    private final List<Hint> priority=new ArrayList<>();
    private final int rings;
    private final int promoted;
    private final List<Prediction> predictions=new ArrayList<>();
    private Column pending;
    private Future<Prediction> job;
    private long submissionNanos;
    private boolean retired;
    private List<Column> current;
    private int next,examined,rayIndex,batches,maxBatchSize;
    private long totalNanos,maxBatchNanos;
    private boolean expanded,ownershipPending;
    private Decision terminal;

    public LandingSearch(MainIslands.Main main,LandingPolicy policy) {
        this(main,policy,false);
    }

    public LandingSearch(MainIslands.Main main,LandingPolicy policy,boolean cold) {
        this(main,policy,cold,null);
    }

    public LandingSearch(MainIslands.Main main,LandingPolicy policy,boolean cold,Column retry) {
        this.main=main;
        this.policy=policy;
        home=new Column(main.x(),main.z());
        samples=LandingColumns.candidates(main);
        rings=Math.min(3,policy.reach()/16);
        promoted=cold && policy.additionalChunks()>0 ? rank(retry) : 0;
        if (!cold || policy.additionalChunks()==0) startArea(home);
    }

    // Move one existing first-sweep candidate ahead of the center. Never
    // add a column, skip clipping, or import the previous dry decision.
    private int rank(Column retry) {
        if (retry!=null) for (int i=0;i<rings;i++) {
            var at=ray(i);
            if (!inside(at)) break;
            if (at.equals(retry)) return i+1;
        }
        return 0;
    }

    private Column opening(int index) {
        if (promoted!=0 && index==0) return outward(0);
        if (index==(promoted==0 ? 0 : 1)) return home;
        return outward(index-1);
    }

    // If the promoted preview is wet but home looks dry and then fails
    // inspection, the next outward probe must still be the first unused ray.
    private Column outward(int index) {
        if (index>=promoted) return ray(index);
        return ray(index==0 ? promoted-1 : index-1);
    }

    /** Only a completed dry first choice that never reached live inspection
     * can be useful on a new contact. The caller must also check timeout. */
    public Column delayedArea() {
        if (ownershipPending || examined!=0 || centers.size()!=1 || priority.isEmpty()) return null;
        var hint=priority.getLast();
        return hint.dry() && !hint.column().equals(home) && centers.getFirst().equals(hint.column())
                ? hint.column() : null;
    }

    public boolean choosingFirstArea() { return centers.isEmpty(); }

    private Decision startArea(Column at) {
        centers.add(at);
        ownershipPending=false;
        current=at.equals(home) ? samples : area(at);
        next=0;
        return new Decision(Step.PREPARE,at,0);
    }

    // Probe the center, then at most one sweep of the configured radii.
    // Charge the center to the same global budget as the outward probes.
    private Decision predict(Column at,Function<Column,? extends Future<Prediction>> submit,boolean deferred) {
        pending=at;
        job=Objects.requireNonNull(submit.apply(at));
        return deferred ? MORE : consume();
    }

    private Decision consume() {
        if (job.state()==Future.State.FAILED)
            throw new CompletionException("Landing preview failed",job.exceptionNow());
        var result=job.resultNow();
        if (result==null || !pending.equals(result.column())) throw new IllegalStateException("Wrong preview result");
        if (!choosingFirstArea() && result.lastStep()==MainIslands.PreviewStep.EXTERIOR)
            throw new IllegalStateException("Exterior preview after first area");
        var at=pending;
        pending=null;
        job=null;
        predictions.add(result);
        if (!choosingFirstArea()) return result.dry() ? startArea(at) : MORE;
        priority.add(new Hint(at,result.dry()));
        if (result.dry()) return startArea(at);
        if (rayIndex==rings || !inside(opening(rayIndex+1))) return startArea(home);
        return MORE;
    }

    /** Retirement cannot interrupt provider code already running. Its result
     * has no callback and can no longer be consumed by this search. */
    public void retire() {
        retired=true;
        if (job!=null) job.cancel(false);
    }

    public boolean waitingForPreview() { return job!=null && !job.isDone(); }

    /** Last operation entered on the current submission. Completion can
     * race a diagnostic read. Only consume() can apply the result. */
    public MainIslands.PreviewStep previewStep() {
        return !retired && job instanceof PreviewTask task ? task.progress.latest : null;
    }

    /** Diagnostics only. Never consume provider data on a status query. */
    public String previewStage() {
        if (job==null) return "idle";
        return switch (job.state()) {
            case CANCELLED -> "cancelled";
            case FAILED -> "failed";
            case SUCCESS -> "returned";
            case RUNNING -> job instanceof PreviewTask task && !task.dispatched ? "queued" : "running";
        };
    }

    private int previews() {
        boolean requestedCenter=!priority.isEmpty() || choosingFirstArea() && pending!=null;
        return rayIndex+(requestedCenter ? 1 : 0);
    }

    private Column ray(int index) {
        int radius=16*(1+(policy.reach()/16-1)*(index%rings)/Math.max(1,rings-1));
        int direction=(index/rings+2*(index%rings))%8;
        var offset=RAYS.get(direction);
        return new Column(main.x()+offset.x()*radius,main.z()+offset.z()*radius);
    }

    /** Current ticket only. A live result can never be inferred from a preview. */
    public Decision advance(Function<Column,Finding> inspect,Predicate<Column> preview) {
        return advance(inspect,c->CompletableFuture.completedFuture(new Prediction(c,preview.test(c),0,0)),false);
    }

    /** Only poll. Consume a completed prediction on a later server tick after
     * the caller has rechecked the traveller and the current landing policy. */
    public Decision advanceAsync(Function<Column,Finding> inspect,
                                 Function<Column,? extends Future<Prediction>> submit) {
        return advance(inspect,submit,true);
    }

    private Decision advance(Function<Column,Finding> inspect,
                             Function<Column,? extends Future<Prediction>> submit,boolean deferred) {
        if (terminal!=null || retired) throw new IllegalStateException("Landing search ended");
        if (waitingForPreview()) return MORE;
        if (job!=null) {
            var answer=measured(true,inspect,submit,deferred);
            if (answer.step()!=Step.CONTINUE || !deferred) return answer;
            // A rejected prediction has no live work left in this area.
            // Spend this tick's single submission on the next candidate.
            // Even an immediately completed answer waits for revalidation
            // on the next tick. Never chain callbacks on the provider thread.
        }
        return measured(false,inspect,submit,deferred);
    }

    // One logical batch includes a submission and its later consumption.
    // When two batches share a tick, charge each server slice exactly once.
    private Decision measured(boolean resuming,Function<Column,Finding> inspect,
                              Function<Column,? extends Future<Prediction>> submit,boolean deferred) {
        int before=examined;
        long start=System.nanoTime();
        try {
            return resuming ? consume() : batch(inspect,submit,deferred);
        } finally {
            // Submission and consumption form one batch. Account for both
            // server slices separately from time queued or on the worker.
            long elapsed=System.nanoTime()-start;
            totalNanos+=elapsed;
            if (!resuming) {
                batches++;
                submissionNanos=elapsed;
            }
            maxBatchNanos=Math.max(maxBatchNanos,resuming ? submissionNanos+elapsed : elapsed);
            maxBatchSize=Math.max(maxBatchSize,examined-before);
        }
    }

    private Decision batch(Function<Column,Finding> inspect,
                           Function<Column,? extends Future<Prediction>> submit,boolean deferred) {
        if (choosingFirstArea()) return predict(opening(priority.isEmpty() ? 0 : ++rayIndex),submit,deferred);
        for (int count=0;count<LIMIT && next<current.size();count++) {
            var column=current.get(next);
            var found=inspect.apply(column);
            if(found.reason()==Reason.OWNERSHIP_PENDING) {
                ownershipPending=true;
                return MORE;
            }
            ownershipPending=false;
            next++;
            examined++;
            if (!expanded && centers.getLast().equals(home)) original.merge(found.reason(),1,Integer::sum);
            total.merge(found.reason(),1,Integer::sum);
            if (found.reason()==Reason.READY)
                return terminal=new Decision(Step.FOUND,column,found.y());
        }
        if (next<current.size()) return MORE;
        // Even an inaccurate preview cannot exclude a modified center.
        if (!centers.contains(home)) return startArea(home);
        // A normal center hit never allocates or sorts a wider search.
        if (!expanded && policy.reach()>0) {
            expanded=true;
            var tried=new HashSet<>(current);
            current=area(home).stream().filter(c->!tried.contains(c)).toList();
            next=0;
            if (!current.isEmpty()) return MORE;
        }
        if (centers.size()<=policy.additionalChunks()) {
            // One metadata probe per tick. Cover near, middle and far rings
            // before trying more directions on the same side.
            while (rayIndex<8*rings && previews()<24) {
                var at=outward(rayIndex++);
                if (!inside(at) || centers.stream().anyMatch(c->sameChunk(c,at))) continue;
                return predict(at,submit,deferred);
            }
        }
        return terminal=new Decision(Step.EXHAUSTED,null,0);
    }

    private static final List<Column> RAYS=List.of(new Column(1,0),new Column(-1,0),new Column(0,1),
            new Column(0,-1),new Column(1,1),new Column(-1,-1),new Column(-1,1),new Column(1,-1));

    private boolean inside(Column c) {
        return c.x()>=main.minX() && c.x()<=main.maxX() && c.z()>=main.minZ() && c.z()<=main.maxZ()
                && Math.abs(c.x()-main.x())<=policy.reach() && Math.abs(c.z()-main.z())<=policy.reach()
                && c.x()>=-30_000_000 && c.x()<30_000_000 && c.z()>=-30_000_000 && c.z()<30_000_000;
    }

    private static boolean sameChunk(Column a,Column b) {
        return a.x()>>4==b.x()>>4 && a.z()>>4==b.z()>>4;
    }

    private List<Column> area(Column center) {
        var columns=new ArrayList<Column>();
        int x0=center.x()&~15,z0=center.z()&~15;
        for (int x=x0;x<x0+16;x++) for (int z=z0;z<z0+16;z++) {
            var candidate=new Column(x,z);
            if (inside(candidate)) columns.add(candidate);
        }
        columns.sort(Comparator.comparingInt(c->{
            int dx=c.x()-center.x(),dz=c.z()-center.z();
            return dx*dx+dz*dz;
        }));
        return List.copyOf(columns);
    }

    public Report report() {
        return new Report(samples.size(),examined,previews(),centers.size(),Map.copyOf(original),Map.copyOf(total),
                List.copyOf(centers),terminal==null ? null : terminal.column(),terminal==null ? 0 : terminal.y(),
                batches,maxBatchSize,totalNanos,maxBatchNanos,List.copyOf(priority),pending,List.copyOf(predictions),ownershipPending);
    }
}
