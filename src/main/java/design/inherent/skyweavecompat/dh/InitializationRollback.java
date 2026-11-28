package design.inherent.skyweavecompat.dh;

import java.util.ArrayDeque;
import java.util.ArrayList;

/** Own only resources acquired by this synchronous native initialization, including nested calls. */
public final class InitializationRollback {
    @FunctionalInterface public interface Initializer<T> { T create() throws Throwable; }
    @FunctionalInterface public interface Release { void run(Throwable failure) throws Throwable; }
    private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();

    private InitializationRollback() {}

    public static <T> T initialize(Initializer<T> initializer) throws Throwable {
        var previous = CURRENT.get();
        var scope = new Scope(); CURRENT.set(scope);
        try { return initializer.create(); }
        catch (Throwable failure) {
            // Cleanup is not further acquisition by this failed initializer (or its parent).
            CURRENT.remove();
            // Withdraw entry points before releasing resources they could otherwise reach.
            for (var action : scope.withdrawals) release(action, failure);
            while (!scope.resources.isEmpty()) release(scope.resources.pop(), failure);
            while (!scope.last.isEmpty()) release(scope.last.pop(), failure);
            throw failure;
        } finally {
            if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
        }
    }

    public static void withdrawOnFailure(Release release) {
        var scope = CURRENT.get(); if (scope != null) scope.withdrawals.add(release);
    }

    public static void releaseOnFailure(Release release) {
        var scope = CURRENT.get(); if (scope != null) scope.resources.push(release);
    }

    /** Storage must outlive the native modules that can still be using it during shutdown. */
    public static void releaseLastOnFailure(Release release) {
        var scope = CURRENT.get(); if (scope != null) scope.last.push(release);
    }

    private static void release(Release action, Throwable failure) {
        try { action.run(failure); }
        catch (Throwable cleanup) { if (cleanup != failure) failure.addSuppressed(cleanup); }
    }

    private static final class Scope {
        final ArrayList<Release> withdrawals = new ArrayList<>();
        final ArrayDeque<Release> resources = new ArrayDeque<>();
        final ArrayDeque<Release> last = new ArrayDeque<>();
    }
}
