package design.inherent.skyweaveprison.state;

import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;
import net.minecraft.nbt.*;
import org.junit.jupiter.api.Test;

class PrisonDataTest {
    @Test void malformedListRetainsExactOriginalAndRefusesInsteadOfBecomingEmpty() {
        var tag=new CompoundTag();tag.putInt("schema",1);tag.putUUID("world",UUID.randomUUID());
        var wrong=new ListTag();wrong.add(StringTag.valueOf("not a node"));tag.put("nodes",wrong);tag.put("players",new ListTag());
        var loaded=PrisonData.load(tag,null);
        assertThrows(IllegalStateException.class,loaded::ledger);
        assertEquals(tag,loaded.save(new CompoundTag(),null));
    }
    @Test void saveAndFreshLoadPreserveSeparatePeopleMappingsAndProfile() {
        var data=new PrisonData();data.verifyProfile("a".repeat(64));var ledger=data.ledger();var player=UUID.randomUUID();
        ledger.place("test:node",new NodeLedger.Position(-128,81,0));
        var destination=new NodeLedger.Destination(ledger.world().toString(),"minecraft:overworld","minecraft:flat","a".repeat(64),"test:island",new NodeLedger.Position(24,90,24));
        ledger.bind("test:node",destination,false);ledger.state(player,"test:node",new NodeLedger.Personal(true,true,true));ledger.visit(player,destination.key());
        var tag=data.save(new CompoundTag(),null);var loaded=PrisonData.load(tag,null);
        assertEquals(ledger.world(),loaded.ledger().world());assertTrue(loaded.ledger().eligible(player,"test:node"));assertFalse(loaded.ledger().eligible(UUID.randomUUID(),"test:node"));
        assertEquals(ledger.nodes(),loaded.ledger().nodes());assertEquals(tag,loaded.save(new CompoundTag(),null));
        assertDoesNotThrow(()->loaded.verifyProfile("a".repeat(64)));
        assertThrows(IllegalStateException.class,()->loaded.verifyProfile("b".repeat(64)));
        assertEquals(tag,loaded.save(new CompoundTag(),null));
    }
    @Test void generatedExitsJoinBothOrdersAfterReopenWithoutAuthoredMappings() {
        var data=new PrisonData();
        data.verifyProfile("f".repeat(64));
        var key=new design.inherent.skyweaveprison.world.MainIslands.Key(-4,5,99L);
        var island=new NodeLedger.Island("f".repeat(64),key);
        var a=UUID.randomUUID(); var b=UUID.randomUUID();
        assertTrue(data.ledger().earn(a,island,NodeLedger.Fact.VISIT));
        assertFalse(data.ledger().earn(a,island,NodeLedger.Fact.VISIT));
        assertTrue(data.ledger().earn(b,island,NodeLedger.Fact.DISCOVERY));
        var ledger=PrisonData.load(data.save(new CompoundTag(),null),null).ledger();
        assertFalse(ledger.eligible(a,island)); assertFalse(ledger.eligible(b,island));
        assertTrue(ledger.earned(a,island,NodeLedger.Fact.VISIT));
        assertFalse(ledger.earned(a,island,NodeLedger.Fact.DISCOVERY));
        assertFalse(ledger.earned(b,island,NodeLedger.Fact.VISIT));
        assertTrue(ledger.earned(b,island,NodeLedger.Fact.DISCOVERY));
        ledger.earn(a,island,NodeLedger.Fact.DISCOVERY);
        assertTrue(ledger.eligible(a,island)); assertFalse(ledger.eligible(b,island));
        ledger.earn(b,island,NodeLedger.Fact.VISIT);
        assertTrue(ledger.eligible(b,island));
        assertFalse(ledger.eligible(b,new NodeLedger.Island("b".repeat(64),key)));
        assertTrue(ledger.nodes().isEmpty());
    }
    @Test void futureSchemaIsNotRewritten() {
        var tag=new CompoundTag();tag.putInt("schema",2);tag.putString("future","preserve this");
        var data=PrisonData.load(tag,null);assertThrows(IllegalStateException.class,data::changed);assertEquals(tag,data.save(new CompoundTag(),null));
    }
}
