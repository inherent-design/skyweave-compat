package design.inherent.skyweaveprison;

import java.util.*;
import java.util.function.Consumer;

/** Finish independent ticket-release attempts after runtime failures, then propagate the cause. */
public final class PrisonTicketRelease {
    private PrisonTicketRelease() {}
    public static <T> void run(Collection<T> owned,Consumer<T> release) {
        var keys=List.copyOf(owned);Objects.requireNonNull(release);
        RuntimeException failure=null;
        for(var key:keys) {
            try {release.accept(key);}
            catch(RuntimeException current) {
                if(failure==null)failure=current;
                else if(current!=failure)failure.addSuppressed(current);
            }
        }
        if(failure!=null)throw failure;
    }
    /** Run the complete release group and its finalizer even after runtime failures. */
    public static <T> void runAllThen(Collection<T> owned,Consumer<T> release,Runnable finish) {
        Objects.requireNonNull(finish);
        run(List.<Runnable>of(()->run(owned,release),finish),Runnable::run);
    }

}
