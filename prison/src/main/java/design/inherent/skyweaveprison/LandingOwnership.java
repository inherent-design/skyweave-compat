/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import design.inherent.skyweaveprison.world.LandingColumns.Column;
import design.inherent.skyweaveprison.world.MainIslands;
import java.util.Objects;
import java.util.concurrent.*;

/** One immutable metadata candidate per trip. No level, player or terrain
 * crosses the worker boundary, and a retired result cannot authorize travel. */
final class LandingOwnership implements AutoCloseable {
    enum Status { PENDING, OWNED, OTHER }
    private final MainIslands provider;
    private final MainIslands.Surface surface;
    private final String profile;
    private final MainIslands.Main main;
    private Column column;
    private FutureTask<Boolean> task;
    private volatile java.util.OptionalInt feet=java.util.OptionalInt.empty();
    java.util.OptionalInt feet() { return feet; }
    private Executor worker;
    private boolean retired;
    private volatile long started=-1,finished=-1;

    LandingOwnership(MainIslands provider,String profile,MainIslands.Main main) {
        this.provider=Objects.requireNonNull(provider);
        surface=provider.surface();
        this.profile=Objects.requireNonNull(profile);
        this.main=Objects.requireNonNull(main);
    }

    boolean matches(MainIslands current,String currentProfile,MainIslands.Main candidate) {
        return !retired && current==provider && current.surface()==surface
                && profile.equals(currentProfile) && main.equals(candidate);
    }

    boolean waitingFor(Column candidate) {
        return !retired && candidate.equals(column) && task!=null && !task.isDone();
    }

    Status poll(MainIslands current,String currentProfile,MainIslands.Main candidate,Column at,Executor executor) {
        if(!matches(current,currentProfile,candidate))throw new IllegalStateException("Prison ownership metadata changed");
        if(task==null || !at.equals(column)) {
            if(task!=null && !task.isDone())throw new IllegalStateException("Ownership candidate changed before completion");
            column=Objects.requireNonNull(at);worker=Objects.requireNonNull(executor);
            started=finished=-1;
            // Capture only the provider's immutable metadata API and exact
            // descriptor/column. Never capture an actor, level or live blocks.
            var boundSurface=surface;var boundMain=main;var boundColumn=at;
            var next=new FutureTask<Boolean>(()->{
                started=System.nanoTime();
                try {
                    if(boundMain.witness()==null)return evaluate(boundSurface,boundMain,boundColumn);
                    feet=boundSurface.feet(boundMain,boundColumn.x(),boundColumn.z());
                    return feet.isPresent();
                }
                finally{finished=System.nanoTime();}
            });
            task=next;
            try{executor.execute(next);}
            catch(RuntimeException failure){next.cancel(false);throw failure;}
        }
        return switch(task.state()) {
            case RUNNING -> Status.PENDING;
            case SUCCESS -> task.resultNow() ? Status.OWNED : Status.OTHER;
            case FAILED -> throw new IllegalStateException("Island ownership lookup failed",task.exceptionNow());
            case CANCELLED -> throw new IllegalStateException("Island ownership lookup was cancelled");
        };
    }

    /** The commit path may reuse only this exact completed result. It never submits work. */
    boolean approved(MainIslands current,String currentProfile,MainIslands.Main candidate,Column at) {
        return matches(current,currentProfile,candidate) && at.equals(column) && task!=null
                && task.state()==Future.State.SUCCESS && Boolean.TRUE.equals(task.resultNow());
    }

    private static boolean evaluate(MainIslands.Surface surface,MainIslands.Main main,Column column) {
        return surface.belongs(main,column.x(),column.z());
    }

    String stage() {
        if(retired)return "retired";
        if(task==null)return "unrequested";
        return switch(task.state()) {
            case RUNNING -> started<0 ? "queued" : "running";
            case SUCCESS -> "returned";
            case FAILED -> "failed";
            case CANCELLED -> "cancelled";
        };
    }
    long queryNanos() { return finished<0 ? -1 : finished-started; }

    @Override public void close() {
        if(retired)return;retired=true;
        if(task!=null) {
            task.cancel(false);
            if(worker instanceof ThreadPoolExecutor pool)pool.remove(task);
        }
    }
}
