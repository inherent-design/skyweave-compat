/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import java.util.function.Supplier;

/** One native dimension change on the calling thread. Listeners may call
 * travel APIs again before the original change returns. No nested operation
 * can inherit the outer call's transition or its travel event. */
final class CrossingGate<P,L,T> {
    private final ThreadLocal<Permit> current=new ThreadLocal<>();

    final class Permit implements AutoCloseable {
        private final P player;
        private final L source,destination;
        private final T transition;
        private final Supplier<String> check;
        private boolean entered,observed,spent;
        private String refusal;

        String refusal() { return refusal; }

        private Permit(P player,L source,L destination,T transition,Supplier<String> check) {
            this.check=check;
            this.player=player;
            this.source=source;
            this.destination=destination;
            this.transition=transition;
        }

        private boolean matches(Object actor,Object from,Object to) {
            return actor==player && source==from && destination==to;
        }

        @Override public void close() {
            if (current.get()!=this) throw new IllegalStateException("Wrong crossing scope");
            current.remove();
        }
    }

    Permit open(P player,L source,L destination,T transition,Supplier<String> check) {
        if (current.get()!=null || player==null || source==null || destination==null
                || source==destination || transition==null || check==null) throw new IllegalStateException("Invalid crossing");
        var permit=new Permit(player,source,destination,transition,check);
        current.set(permit);
        return permit;
    }

    boolean inFlight(P player) {
        var permit=current.get();
        return permit!=null && permit.player==player;
    }

    // The native hook has returned. Keep its veto and consume the permission
    // before querying live state, even when that query refuses or reenters.
    boolean afterTravel(P player,L source,L destination,T transition,boolean crossing,boolean allowed) {
        var permit=current.get();
        if (permit==null || permit.transition!=transition) return allowed && !crossing;
        if (!permit.observed || permit.spent || !permit.matches(player,source,destination)) return false;
        permit.spent=true;
        if (!allowed) return false;
        permit.refusal=permit.check.get();
        return permit.refusal==null;
    }

    boolean enter(P player,L source,L destination,T transition) {
        var permit=current.get();
        if (permit==null || permit.entered || permit.transition!=transition
                || !permit.matches(player,source,destination)) return false;
        permit.entered=true;
        return true;
    }

    boolean travel(P player,L source,L destination) {
        var permit=current.get();
        if (permit==null || !permit.entered || permit.observed
                || !permit.matches(player,source,destination)) return false;
        permit.observed=true;
        return true;
    }
}
