/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.sable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.function.BooleanSupplier;

/** Defer only mass-invalid retirement during one synchronous native block transfer. */
public final class TransferRetirement {
    private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();
    private TransferRetirement() {}

    public static void transfer(Runnable original) {
        if (CURRENT.get() != null) { original.run(); return; }
        try (var scope = new Scope()) {
            CURRENT.set(scope);
            original.run();
        }
    }

    public static boolean destruction(Object body, BooleanSupplier stillInvalidAndLive, Runnable original) {
        var scope = CURRENT.get();
        if (scope == null) return false;
        var pending = scope.pending(body, stillInvalidAndLive);
        if (pending.destruction == null) pending.destruction = original;
        return true;
    }

    public static boolean removal(Object body, BooleanSupplier stillInvalidAndLive, Runnable original) {
        var scope = CURRENT.get();
        if (scope == null) return false;
        var pending = scope.pending(body, stillInvalidAndLive);
        if (pending.removal == null) pending.removal = original;
        return true;
    }

    private static final class Pending {
        final BooleanSupplier stillInvalidAndLive;
        Runnable destruction, removal;
        Pending(BooleanSupplier stillInvalidAndLive) { this.stillInvalidAndLive = stillInvalidAndLive; }
        void finish() {
            if (!stillInvalidAndLive.getAsBoolean()) return;
            if (destruction != null) destruction.run();
            if (removal != null) removal.run();
        }
    }

    private static final class Scope implements AutoCloseable {
        final IdentityHashMap<Object, Pending> bodies = new IdentityHashMap<>();
        final ArrayList<Pending> order = new ArrayList<>();
        Pending pending(Object body, BooleanSupplier condition) {
            var found = bodies.get(body);
            if (found == null) { found = new Pending(condition); bodies.put(body, found); order.add(found); }
            return found;
        }
        @Override public void close() {
            // Deferred native callbacks must not enqueue themselves into the completed transfer.
            CURRENT.remove();
            Throwable failure = null;
            for (var pending : order) {
                try { pending.finish(); }
                catch (RuntimeException | Error next) {
                    if (failure == null) failure = next;
                    else if (failure != next) failure.addSuppressed(next);
                }
            }
            if (failure instanceof RuntimeException runtime) throw runtime;
            if (failure instanceof Error error) throw error;
        }
    }
}
