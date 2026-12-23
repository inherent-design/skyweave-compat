package design.inherent.skyweaveprison;

import design.inherent.skyweaveprison.state.NodeLedger;
import design.inherent.skyweaveprison.world.MainIslands;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static design.inherent.skyweaveprison.IslandTravel.Discovery.*;
import static design.inherent.skyweaveprison.state.NodeLedger.Fact.*;

class PrisonDiscoveryBindingTest {
    private final String profile="a".repeat(64);
    private final MainIslands.Main cached=new MainIslands.Main(new MainIslands.Key(-1,-1,42),-100,80,-100,
            -200,0,-200,0,160,0);
    private MainIslands source(AtomicReference<MainIslands.Main> current) {
        return new MainIslands(512,1,(x,z)->{
            assertEquals(-1,x);assertEquals(-1,z);
            return current.get();
        });
    }

    @Test void cachedExitCannotGrantDiscoveryAfterItsCellIsRejectedOrChanged() {
        var variants=Arrays.asList(null,
                new MainIslands.Main(new MainIslands.Key(-1,-1,43),-100,80,-100,-200,0,-200,0,160,0),
                new MainIslands.Main(cached.key(),-100,81,-100,-200,0,-200,0,160,0),
                new MainIslands.Main(cached.key(),-100,80,-100,-200,0,-200,0,161,0));
        for(var replacement:variants) {
            var ledger=new NodeLedger(UUID.randomUUID());
            var player=UUID.randomUUID();var peer=UUID.randomUUID();
            var island=new NodeLedger.Island(profile,cached.key());
            ledger.earn(player,island,VISIT);
            var before=Set.copyOf(ledger.visits().get(player));
            assertEquals(STALE,IslandTravel.discover(ledger,player,profile,source(new AtomicReference<>(replacement)),cached));
            assertEquals(before,ledger.visits().get(player));
            assertFalse(ledger.earned(player,island,DISCOVERY));
            assertFalse(ledger.eligible(player,island));
            assertFalse(ledger.earned(peer,island,VISIT));
        }
    }

    @Test void validDiscoveryIsPersonalIdempotentAndSurvivesLaterMappingRefusal() {
        var ledger=new NodeLedger(UUID.randomUUID());var player=UUID.randomUUID();var peer=UUID.randomUUID();
        var current=new AtomicReference<>(cached);var source=source(current);
        var island=new NodeLedger.Island(profile,cached.key());
        ledger.earn(player,island,VISIT);
        assertEquals(NEW,IslandTravel.discover(ledger,player,profile,source,cached));
        assertEquals(KNOWN,IslandTravel.discover(ledger,player,profile,source,cached));
        var earned=Set.copyOf(ledger.visits().get(player));
        current.set(null);
        assertEquals(STALE,IslandTravel.discover(ledger,player,profile,source,cached));
        assertEquals(earned,ledger.visits().get(player));
        assertTrue(ledger.eligible(player,island));
        assertFalse(ledger.eligible(peer,island));
    }

    @Test void aFailedProviderCannotCreateOrErasePersonalFacts() {
        var ledger=new NodeLedger(UUID.randomUUID());var player=UUID.randomUUID();
        var island=new NodeLedger.Island(profile,cached.key());ledger.earn(player,island,VISIT);
        var before=Set.copyOf(ledger.visits().get(player));
        var bad=new MainIslands(512,1,(x,z)->{throw new IllegalStateException("provider unavailable");});
        assertThrows(IllegalStateException.class,()->IslandTravel.discover(ledger,player,profile,bad,cached));
        assertEquals(before,ledger.visits().get(player));
    }
}
