/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import design.inherent.skyweaveprison.state.NodeLedger;
import java.util.*;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VisitObservationsTest {
    private static final String JSON="""
            {"schema":1,"enabled":true,"horizontal_margin":64,"above_margin":64}
            """;
    private static final VisitPolicy ACTIVE=VisitPolicy.parse(JSON);
    private static final VisitSweep.Position HERE=new VisitSweep.Position(-10,91,-10);

    private static MainIslands.Main main(int x,int z) {
        return new MainIslands.Main(new MainIslands.Key(x,z,100*x+z),0,24,0,-2,20,-2,2,26,2);
    }

    @Test void aClosedCourtCannotEarnCreditAlongsideAnEligibleMember() {
        var open=main(0,0);
        var closed=new MainIslands.Main(main(0,1).key(),0,24,0,-2,20,-2,2,26,2,
                null,false,"GROUP_SITE","group");
        var provider=new MainIslands.Regional() {
            public List<MainIslands.Main> mains(int x,int z,int maxX,int maxZ) { return List.of(closed,open); }
            public boolean current(MainIslands.Main m) { return true; }
            public boolean visited(MainIslands.Main m,VisitSweep sweep) {
                assertSame(open,m,"a closed court must not request a visit");
                return true;
            }
        };
        var islands=new MainIslands(2048,0,provider);
        assertFalse(islands.accepts(closed));
        var queue=new VisitObservations();
        queue.configure(ACTIVE);
        var hits=new ArrayList<MainIslands.Main>();
        queue.sample(islands,HERE);
        queue.advance(Runnable::run,hits::add);
        queue.advance(Runnable::run,hits::add);
        assertEquals(List.of(open),hits);
        assertEquals(1,queue.metrics().hits());
        assertEquals(0,queue.metrics().pending());
    }

    @Test void aStaleCompletedCellAllowsLaterCreditAndAStationaryRetry() {
        var first=main(-1,-1);var second=main(-1,0);
        var accepted=new java.util.concurrent.atomic.AtomicReference<MainIslands.Main>(first);
        var source=new MainIslands(1024,0,(x,z)-> x==-1 && z==-1 ? accepted.get() : x==-1 && z==0 ? second : null);
        var queue=new VisitObservations();queue.configure(ACTIVE);
        var workers=new ArrayDeque<Runnable>();var hits=new HashSet<MainIslands.Key>();
        queue.sample(source,HERE);
        queue.advanceValidated(workers::add,m->fail("worker has not returned"));
        workers.removeFirst().run();
        accepted.set(null);
        queue.advanceValidated(workers::add,m->{
            if(!source.accepts(m))return false;
            hits.add(m.key());return true;
        });
        assertFalse(hits.contains(first.key()));
        assertTrue(hits.contains(second.key()));
        assertEquals(1,queue.metrics().hits());
        accepted.set(first);
        queue.sample(source,HERE);
        assertEquals(2,queue.metrics().samples());
        assertEquals(0,queue.metrics().repeated());
        queue.advanceValidated(workers::add,m->fail("retry worker not run"));
        workers.removeFirst().run();
        queue.advanceValidated(workers::add,m->{
            if(!source.accepts(m))return false;
            hits.add(m.key());return true;
        });
        assertTrue(hits.contains(first.key()));
        assertTrue(hits.contains(second.key()));
    }

    @Test void exactPolicyTypesAndIndependentMargins() {
        assertEquals(new VisitPolicy(true,64,64),ACTIVE);
        for (var broken:List.of(JSON.replace("64","129"),JSON.replace("64","-1"),JSON.replace("64","1.5"),
                JSON.replace("64","\"64\""),JSON.replace("true","1"),JSON.replace("schema","version"),
                JSON.replace("true","false,\"enabled\":true"),JSON+"{}",JSON.replace("true","\"true\""),
                JSON.replace("1,","2,"),JSON.replace("}",",\"extra\":0}")))
            assertThrows(RuntimeException.class,()->VisitPolicy.parse(broken),broken);
        var target=main(0,0);
        assertTrue(VisitSweep.sample(ACTIVE,null,HERE).touches(target));
        assertFalse(VisitSweep.sample(new VisitPolicy(true,64,63),null,HERE).touches(target));
        assertFalse(VisitSweep.sample(new VisitPolicy(true,10,64),null,HERE).touches(target));
        assertFalse(VisitSweep.sample(VisitPolicy.OFF,null,new VisitSweep.Position(0,24,0)).touches(target));
        assertFalse(VisitSweep.sample(ACTIVE,null,new VisitSweep.Position(0,19.99,0)).touches(target));
    }

    @Test void resumesAllOverlapsWithoutWaitingOrResamplingStationaryPlayers() {
        var calls=new AtomicInteger();
        var source=new MainIslands(1024,3,(x,z)->{
            calls.incrementAndGet();
            return (x==0 && z==0) ? null : main(x,z);
        });
        var queue=new VisitObservations();
        queue.configure(ACTIVE);
        var workers=new ArrayDeque<Runnable>();
        var credited=new HashSet<MainIslands.Key>();
        queue.sample(source,HERE);
        for (int i=0;i<10;i++) {
            queue.sample(source,HERE);
            queue.advance(workers::add,m->fail("worker has not run"));
        }
        assertEquals(0,calls.get());
        assertEquals(1,workers.size());
        for (int i=0;i<4;i++) {
            workers.removeFirst().run();
            assertEquals(16*(i+1),calls.get());
            queue.advance(workers::add,m->assertTrue(credited.add(m.key())));
        }
        assertEquals(63,credited.size());
        var metrics=queue.metrics();
        assertEquals(1,metrics.samples());
        assertEquals(10,metrics.repeated());
        assertEquals(4,metrics.batches());
        assertEquals(64,metrics.cells());
        assertEquals(63,metrics.candidates());
        assertEquals(63,metrics.hits());
        assertEquals(0,metrics.pending());
        assertTrue(workers.isEmpty());
    }

    @Test void offAndShrinkDiscardUncommittedWorkWithoutRevokingHistory() {
        var source=new MainIslands(1024,0,(x,z)-> x==0 && z==0 ? main(x,z) : null);
        var queue=new VisitObservations();
        var ledger=new NodeLedger(UUID.randomUUID());
        var island=new NodeLedger.Island("f".repeat(64),main(0,0).key());
        var owner=UUID.randomUUID();
        var other=UUID.randomUUID();
        ledger.earn(owner,island,NodeLedger.Fact.DISCOVERY);
        queue.configure(ACTIVE);
        queue.sample(source,HERE);
        queue.advance(Runnable::run,m->fail());
        queue.advance(Runnable::run,m->ledger.earn(owner,island,NodeLedger.Fact.VISIT));
        assertTrue(ledger.eligible(owner,island));
        queue.interrupt();
        queue.sample(source,HERE);
        queue.advance(Runnable::run,m->fail());
        queue.configure(VisitPolicy.OFF);
        queue.sample(source,HERE);
        queue.advance(r->fail("disabled work"),m->fail("stale result"));
        queue.configure(ACTIVE);
        queue.sample(source,HERE);
        queue.advance(Runnable::run,m->fail());
        queue.configure(new VisitPolicy(true,0,0));
        queue.sample(source,HERE);
        for (int i=0;i<3;i++) queue.advance(Runnable::run,m->ledger.earn(other,island,NodeLedger.Fact.VISIT));
        assertFalse(ledger.earned(other,island,NodeLedger.Fact.VISIT));
        assertTrue(ledger.eligible(owner,island));
    }

    @Test void teleportBreaksContinuityAndSaturationIsExplicit() {
        var source=new MainIslands(1024,1,(x,z)-> x==0 && z==0 ? main(x,z) : null);
        var west=new VisitSweep.Position(-200,23,0);
        var east=new VisitSweep.Position(200,23,0);
        var queue=new VisitObservations();
        queue.configure(ACTIVE);
        queue.sample(source,west);
        queue.interrupt();
        queue.sample(source,east);
        for (int i=0;i<4;i++) queue.advance(Runnable::run,m->fail("teleport credited"));
        for (int i=0;i<8;i++) queue.sample(source,i%2==0 ? west : east);
        assertThrows(IllegalStateException.class,()->queue.sample(source,west));
        assertEquals(8,queue.metrics().peakQueue());
        assertEquals(1,queue.metrics().refused());
        var hits=new AtomicInteger();
        for (int i=0;i<10;i++) queue.advance(Runnable::run,m->hits.incrementAndGet());
        assertEquals(8,hits.get());
        assertEquals(0,queue.metrics().pending());
    }

    @Test void failedMetadataReadDoesNotPoisonTheStationaryRetry() {
        var healthy=new MainIslands(1024,0,(x,z)-> x==0 && z==0 ? main(x,z) : null);
        var failed=new MainIslands(1024,0,(x,z)->{throw new IllegalStateException("unavailable");});
        var queue=new VisitObservations();
        queue.configure(ACTIVE);
        queue.sample(failed,HERE);
        queue.advance(Runnable::run,m->fail());
        assertThrows(CompletionException.class,()->queue.advance(Runnable::run,m->fail()));
        queue.sample(healthy,HERE);
        queue.advance(Runnable::run,m->fail());
        queue.advance(Runnable::run,m->assertEquals(main(0,0),m));
        assertEquals(1,queue.metrics().hits());
    }
}
