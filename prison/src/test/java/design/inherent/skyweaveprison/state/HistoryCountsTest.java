package design.inherent.skyweaveprison.state;

import java.util.UUID;
import design.inherent.skyweaveprison.world.MainIslands;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HistoryCountsTest {
    @Test void discoveryIsNotAVisitAndAnotherPlayersHistoryIsPrivate() {
        var ledger=new NodeLedger(UUID.randomUUID());
        var player=UUID.randomUUID();var peer=UUID.randomUUID();
        var island=new NodeLedger.Island("a".repeat(64),new MainIslands.Key(0,0,42));
        ledger.earn(player,island,NodeLedger.Fact.DISCOVERY);
        assertEquals(new NodeLedger.HistoryCounts(0,1,0),ledger.history(player));
        assertEquals(new NodeLedger.HistoryCounts(0,0,0),ledger.history(peer));
        ledger.earn(player,island,NodeLedger.Fact.VISIT);
        assertEquals(new NodeLedger.HistoryCounts(1,1,0),ledger.history(player));
        assertFalse(ledger.earn(player,island,NodeLedger.Fact.VISIT));
        assertEquals(1,ledger.history(player).visits());
    }
}
