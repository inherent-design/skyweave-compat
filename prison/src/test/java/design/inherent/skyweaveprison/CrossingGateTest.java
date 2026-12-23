/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CrossingGateTest {
    private record Actor(UUID id) {}
    private record Transition(int x) {}
    private final Actor actor=new Actor(UUID.randomUUID());
    private final Transition approved=new Transition(41);
    private final Object source=new Object(),destination=new Object();
    private final CrossingGate<Actor,Object,Transition> gate=new CrossingGate<>();

    @Test void exactActorAndNativeTransitionAreRequiredEvenForEqualValues() {
        var replacement=new Actor(actor.id());
        assertFalse(gate.enter(actor,source,destination,approved));
        try (var scope=gate.open(actor,source,destination,approved,()->null)) {
            assertFalse(gate.travel(actor,source,destination));
            assertFalse(gate.enter(replacement,source,destination,approved));
            assertFalse(gate.enter(actor,source,destination,new Transition(41)));
            assertFalse(gate.enter(actor,source,new Object(),approved));
            assertFalse(gate.enter(actor,destination,source,approved));
            assertTrue(gate.enter(actor,source,destination,approved));
            assertFalse(gate.travel(replacement,source,destination));
            assertFalse(gate.travel(actor,source,new Object()));
            assertFalse(gate.travel(actor,destination,source));
            assertTrue(gate.travel(actor,source,destination));
        }
    }

    @Test void listenerCannotStartAnotherTransitionOrSpendTheTravelEventTwice() {
        try (var scope=gate.open(actor,source,destination,approved,()->null)) {
            assertFalse(CompletableFuture.supplyAsync(()->gate.enter(actor,source,destination,approved)).join());
            assertTrue(gate.enter(actor,source,destination,approved));
            assertThrows(IllegalStateException.class,()->gate.open(actor,source,destination,new Transition(42),()->null));
            assertFalse(gate.enter(actor,source,destination,approved));
            assertFalse(CompletableFuture.supplyAsync(()->gate.travel(actor,source,destination)).join());
            assertTrue(gate.travel(actor,source,destination));
            assertFalse(gate.travel(actor,source,destination));
            assertFalse(gate.enter(actor,source,destination,new Transition(42)));
        }
        assertFalse(gate.enter(actor,source,destination,approved));
        assertFalse(gate.travel(actor,source,destination));
    }

    @Test void failureDropsTheUnspentEventAndAllowsFreshTravel() {
        assertThrows(IllegalArgumentException.class,()->{
            try (var scope=gate.open(actor,source,destination,approved,()->null)) {
                assertTrue(gate.enter(actor,source,destination,approved));
                throw new IllegalArgumentException("listener failure");
            }
        });
        assertFalse(gate.travel(actor,source,destination));
        try (var scope=gate.open(actor,destination,source,approved,()->null)) {
            assertTrue(gate.enter(actor,destination,source,approved));
            assertTrue(gate.travel(actor,destination,source));
        }
    }

    private boolean complete(boolean accepted) {
        return gate.afterTravel(actor,source,destination,approved,true,accepted);
    }

    @Test void liveCheckRunsOnlyAfterTheExactTravelEventAndCannotBeReused() {
        assertFalse(complete(true));
        assertTrue(gate.afterTravel(actor,source,destination,approved,false,true));
        assertFalse(gate.afterTravel(actor,source,destination,approved,false,false));
        try (var scope=gate.open(actor,source,destination,approved,()->{
            assertFalse(complete(true));
            return null;
        })) {
            assertTrue(gate.inFlight(actor));
            assertFalse(gate.inFlight(new Actor(actor.id())));
            assertFalse(complete(true));
            assertTrue(gate.enter(actor,source,destination,approved));
            assertFalse(complete(true));
            assertTrue(gate.travel(actor,source,destination));
            assertFalse(CompletableFuture.supplyAsync(()->complete(true)).join());
            assertFalse(gate.afterTravel(actor,source,destination,new Transition(41),true,true));
            assertFalse(gate.afterTravel(new Actor(actor.id()),source,destination,approved,true,true));
            assertFalse(gate.afterTravel(actor,destination,destination,approved,false,true));
            assertFalse(gate.afterTravel(actor,source,new Object(),approved,true,true));
            assertTrue(complete(true));
            assertNull(scope.refusal());
            assertFalse(complete(true));
        }
        assertFalse(gate.inFlight(actor));
        assertFalse(complete(true));
    }

    @Test void listenerVetoCannotBeOverriddenAndSkipsTheLiveRead() {
        try (var scope=gate.open(actor,source,destination,approved,()->fail("vetoed"))) {
            assertTrue(gate.enter(actor,source,destination,approved));
            assertTrue(gate.travel(actor,source,destination));
            assertFalse(complete(false));
            assertFalse(complete(true));
            assertNull(scope.refusal());
        }
    }

    @Test void aLateOccupantRefusesTheHandoffUntilFreshAuthorization() {
        var blocker=new java.util.concurrent.atomic.AtomicReference<String>();
        try (var scope=gate.open(actor,source,destination,approved,blocker::get)) {
            assertTrue(gate.enter(actor,source,destination,approved));
            assertTrue(gate.travel(actor,source,destination));
            blocker.set("occupied");
            assertFalse(complete(true));
            blocker.set(null);
            assertFalse(complete(true));
            assertEquals("occupied",scope.refusal());
        }
        try (var scope=gate.open(actor,source,destination,approved,blocker::get)) {
            assertTrue(gate.enter(actor,source,destination,approved));
            assertTrue(gate.travel(actor,source,destination));
            assertTrue(complete(true));
            assertNull(scope.refusal());
        }
    }
}
