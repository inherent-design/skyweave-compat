package design.inherent.skyweaveprison.state;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class NodeLedgerTest {
    @Test void visitingAMainClusterDoesNotGrantItsSatelliteVisit() {
        var ledger=new NodeLedger(UUID.randomUUID());var player=UUID.randomUUID();
        ledger.place("test:main",new NodeLedger.Position(0,81,0));ledger.place("test:satellite_node",new NodeLedger.Position(2,81,0));
        var main=destination(ledger,"test:cluster");ledger.bind("test:main",main,false);
        var satellite=new NodeLedger.Destination(ledger.world().toString(),"minecraft:overworld","minecraft:flat","a".repeat(64),"test:cluster","test:satellite",true,new NodeLedger.Position(80,90,-20));
        ledger.bind("test:satellite_node",satellite,false);ledger.state(player,"test:satellite_node",new NodeLedger.Personal(true,true,true));
        ledger.visit(player,main.key());assertFalse(ledger.eligible(player,"test:satellite_node"));
        assertEquals("test:satellite_node",ledger.reverse(satellite.key()).orElseThrow().id());
    }
    @Test void personalEligibilityNeedsVisitDiscoveryStabilizationAndAwakeningIndependently() {
        var l=new NodeLedger(UUID.randomUUID());var a=UUID.randomUUID();var b=UUID.randomUUID();
        l.place("test:node",new NodeLedger.Position(72,81,72));var d=destination(l,"test:cluster");l.bind("test:node",d,false);
        for(int flags=0;flags<8;flags++) {
            l.state(a,"test:node",new NodeLedger.Personal((flags&1)!=0,(flags&2)!=0,(flags&4)!=0));assertFalse(l.eligible(a,"test:node"));
        }
        l.visit(a,d.key());assertTrue(l.eligible(a,"test:node"));assertFalse(l.eligible(b,"test:node"));
        l.state(b,"test:node",new NodeLedger.Personal(true,true,true));assertFalse(l.eligible(b,"test:node"));
        l.unbind("test:node");assertFalse(l.eligible(a,"test:node"));assertTrue(l.state(a,"test:node").awakened());
    }
    @Test void mappingIsUniqueInBothDirectionsAndReplacementIsExplicit() {
        var l=new NodeLedger(UUID.randomUUID());l.place("test:a",new NodeLedger.Position(0,81,0));l.place("test:b",new NodeLedger.Position(-128,81,-128));
        var d=destination(l,"test:cluster");l.bind("test:a",d,false);assertEquals("test:a",l.reverse(d.key()).orElseThrow().id());
        assertThrows(IllegalArgumentException.class,()->l.bind("test:a",d,false));
        assertThrows(IllegalArgumentException.class,()->l.bind("test:b",d,false));
        assertThrows(IllegalArgumentException.class,()->l.place("test:c",new NodeLedger.Position(0,81,0)));
        var other=destination(l,"test:other");l.bind("test:a",other,true);assertTrue(l.reverse(d.key()).isEmpty());
    }
    @Test void removedNodesAndRemapsDoNotGrantOrDeletePersonalFacts() {
        var l=new NodeLedger(UUID.randomUUID());var player=UUID.randomUUID();l.place("test:a",new NodeLedger.Position(0,81,0));
        var old=destination(l,"test:old");l.bind("test:a",old,false);l.visit(player,old.key());l.state(player,"test:a",new NodeLedger.Personal(true,true,true));
        l.bind("test:a",destination(l,"test:new"),true);assertFalse(l.eligible(player,"test:a"));
        l.remove("test:a");assertTrue(l.state(player,"test:a").awakened());assertTrue(l.visited(player,old.key()));
    }
    @Test void foreignWorldAndInvalidPositionsAreRejectedBeforeMutation() {
        var l=new NodeLedger(UUID.randomUUID());l.place("test:a",new NodeLedger.Position(0,81,0));
        var d=destination(new NodeLedger(UUID.randomUUID()),"test:cluster");assertThrows(IllegalArgumentException.class,()->l.bind("test:a",d,false));
        assertNull(l.node("test:a").destination());assertThrows(IllegalArgumentException.class,()->new NodeLedger.Position(Integer.MIN_VALUE,80,0));
    }
    private static NodeLedger.Destination destination(NodeLedger l,String cluster) {
        return new NodeLedger.Destination(l.world().toString(),"minecraft:overworld","minecraft:flat","a".repeat(64),cluster,new NodeLedger.Position(40,90,-20));
    }
}
