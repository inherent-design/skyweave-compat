/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import design.inherent.skyweaveprison.ExitStatus.Pending;
import design.inherent.skyweaveprison.state.NodeLedger;
import design.inherent.skyweaveprison.state.PrisonData;
import design.inherent.skyweaveprison.world.MainIslands;
import design.inherent.skyweaveprison.world.LandingColumns;
import design.inherent.skyweaveprison.world.LandingPolicy;
import design.inherent.skyweaveprison.world.LandingSearch;
import design.inherent.skyweaveprison.world.VisitPolicy;
import design.inherent.skyweaveprison.world.VisitSweep;
import java.util.HashSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import static design.inherent.skyweaveprison.ExitStatus.Cell.*;
import static design.inherent.skyweaveprison.state.NodeLedger.Fact.*;
import static org.junit.jupiter.api.Assertions.*;

class ExitStatusTest {
    @org.junit.jupiter.api.Test void ownershipWaitIsNotReportedAsChunkLoadingOrARetryHint() {
        var main=new MainIslands.Main(KEY,-1115,375,-1361,-2344,-34,-2587,114,784,-135);
        var search=new LandingSearch(main,new LandingPolicy(3,64),true);
        for(int i=0;i<4;i++)search.advance(c->{throw new AssertionError();},c->c.x()==-1051 && c.z()==-1297);
        search.advance(c->new LandingSearch.Finding(LandingSearch.Reason.OWNERSHIP_PENDING,0),c->{throw new AssertionError();});
        search.retire();
        org.junit.jupiter.api.Assertions.assertTrue(search.report().ownershipPending());
        org.junit.jupiter.api.Assertions.assertNull(search.delayedArea());
        org.junit.jupiter.api.Assertions.assertEquals("held_ownership_timeout",ExitStatus.advice("held_timeout",search.report(),false));
    }

    @Test void pendingOwnershipRemainsSpecificAfterEarlierLiveRejections() {
        var main=new MainIslands.Main(KEY,0,70,0,-32,0,-32,32,160,32);
        var search=new LandingSearch(main,LandingPolicy.CENTER);
        var calls=new java.util.concurrent.atomic.AtomicInteger();
        search.advance(c->new LandingSearch.Finding(calls.getAndIncrement()==0
                ? LandingSearch.Reason.WET : LandingSearch.Reason.OWNERSHIP_PENDING,71),
                c->{throw new AssertionError("unexpected preview");});
        assertEquals(1,search.report().examined());
        assertTrue(search.report().ownershipPending());
        search.retire();
        assertEquals("held_ownership_timeout",ExitStatus.advice("held_timeout",search.report(),false));
    }

    private static final MainIslands.Key KEY=new MainIslands.Key(-1,-1,-8873030937532691034L);

    @Test void timeoutPreferenceIsShortLivedAndSpecificToOneDoorAndMapping() {
        var main=new MainIslands.Main(KEY,-1115,375,-1361,-2344,-34,-2587,114,784,-135);
        var id=new NodeLedger.Island("a".repeat(64),KEY);
        var exit=new BlockPos(-140,73,-171);
        var contact=new IslandTravel.Contact(exit,main,id);
        var policy=new LandingPolicy(3,64);
        var area=new LandingColumns.Column(-1051,-1297);
        var retry=new IslandTravel.Retry(contact,policy,area,218);
        assertTrue(retry.nearby(exit.east(2),218));
        assertFalse(retry.nearby(exit.east(3),119));
        assertFalse(retry.nearby(exit,219));
        assertEquals(area,retry.forContact(contact,policy,218));
        assertNull(retry.forContact(contact,policy,219));
        assertNull(retry.forContact(contact,new LandingPolicy(1,64),140));
        assertNull(retry.forContact(new IslandTravel.Contact(exit.above(),main,id),policy,140));
        assertNull(retry.forContact(new IslandTravel.Contact(exit,main,
                new NodeLedger.Island("b".repeat(64),KEY)),policy,140));
    }

    @Test void newContactAfterRestartUsesCurrentPolicyAndTheSamePersonalHistory() {
        var id=new NodeLedger.Island("a".repeat(64),KEY);
        var owner=UUID.randomUUID();
        var peer=UUID.randomUUID();
        var data=new PrisonData();
        data.verifyProfile("a".repeat(64));
        assertEquals("unvisited_paused",IslandTravel.refusal(data.ledger().earn(owner,id,DISCOVERY),false));
        var saved=data.save(new CompoundTag(),null);
        var reopened=PrisonData.load(saved,null);
        var ledger=reopened.ledger();
        assertEquals("saved_paused",ExitStatus.answer(ledger,owner,id,false,"cancelled",Pending.NONE));
        assertEquals("visit_required_paused",IslandTravel.refusal(ledger.earn(owner,id,DISCOVERY),false));
        assertEquals("visit_required",IslandTravel.refusal(ledger.earn(owner,id,DISCOVERY),true));
        assertEquals("discovered",ExitStatus.answer(ledger,owner,id,true,"cancelled",Pending.NONE));
        assertFalse(ledger.eligible(owner,id));
        assertEquals(saved,reopened.save(new CompoundTag(),null));
        assertEquals("unvisited",IslandTravel.refusal(ledger.earn(peer,id,DISCOVERY),true));
        ledger.earn(owner,id,VISIT);
        assertEquals("eligible",ExitStatus.answer(ledger,owner,id,false,null,Pending.NONE));
        assertTrue(ledger.eligible(owner,id));
        assertFalse(ledger.eligible(peer,id));
    }

    @Test void timeoutIsLocalToAnEligibleHeldExitAndNeverRearmsIt() {
        var data=new PrisonData();
        var id=new NodeLedger.Island("a".repeat(64),KEY);
        var actor=UUID.randomUUID();
        data.ledger().earn(actor,id,DISCOVERY);
        assertEquals("discovered",ExitStatus.answer(data.ledger(),actor,id,true,"timeout",Pending.NONE));
        data.ledger().earn(actor,id,VISIT);
        var saved=data.save(new CompoundTag(),null);
        for (boolean detecting:new boolean[]{true,false}) {
            assertEquals("held_timeout",ExitStatus.answer(data.ledger(),actor,id,detecting,"timeout",Pending.NONE));
            assertEquals("held",ExitStatus.answer(data.ledger(),actor,id,detecting,"cancelled",Pending.NONE));
            assertEquals("eligible",ExitStatus.answer(data.ledger(),actor,id,detecting,null,Pending.NONE));
            assertEquals("preparing",ExitStatus.answer(data.ledger(),actor,id,detecting,"timeout",Pending.HERE));
        }
        assertEquals(saved,data.save(new CompoundTag(),null));
    }

    @Test void retiredSearchDistinguishesChoosingAnAreaFromWaitingForTerrain() {
        var main=new MainIslands.Main(KEY,-1115,375,-1361,-2344,-34,-2587,114,784,-135);
        var search=new LandingSearch(main,new LandingPolicy(3,64),true);
        var future=new java.util.concurrent.CompletableFuture<LandingSearch.Prediction>();
        search.advanceAsync(c->fail(),c->future);
        search.retire();
        var timeout=search.report();
        assertEquals("held_preview_timeout",ExitStatus.advice("held_timeout",timeout,false));
        assertEquals("eligible",ExitStatus.advice("eligible",timeout,false));
        assertTrue(future.isCancelled());
        assertEquals(timeout,search.report());

        var center=new LandingSearch(main,new LandingPolicy(3,64),true);
        center.advance(c->fail(),c->true);
        assertNull(center.delayedArea());
        assertEquals("held_loading_timeout",ExitStatus.advice("held_timeout",center.report(),false));
        center.advance(c->new LandingSearch.Finding(LandingSearch.Reason.WET,0),c->fail());
        assertTrue(center.report().examined()>0);
        assertEquals("held_timeout",ExitStatus.advice("held_timeout",center.report(),false));
    }

    @Test void sameAreaAdviceIsPrivateAndNeverConsumesOrPromisesALanding() {
        var main=new MainIslands.Main(KEY,-1115,375,-1361,-2344,-34,-2587,114,784,-135);
        var search=new LandingSearch(main,new LandingPolicy(3,64),true);
        for (int i=0;i<4;i++) search.advance(c->fail(),c->c.x()==-1051 && c.z()==-1297);
        search.retire();
        var report=search.report();
        assertEquals(new LandingColumns.Column(-1051,-1297),search.delayedArea());
        for (int i=0;i<2;i++) {
            assertEquals("held_retry",ExitStatus.advice("held_timeout",report,true));
            assertEquals("retry",ExitStatus.advice("eligible",report,true));
            for (String reply:new String[]{"preparing","held","visited","unvisited","discovered","paused","saved_paused"})
                assertEquals(reply,ExitStatus.advice(reply,report,true));
        }
        assertEquals("held_loading_timeout",ExitStatus.advice("held_timeout",report,false));
        assertEquals("eligible",ExitStatus.advice("eligible",report,false));
        assertEquals(report,search.report());
        assertNull(report.selected());
    }

    @Test void oneLevelApproachCannotReadThroughWallsOrChooseBetweenTwoExits() {
        for (int y:new int[]{49,73,97}) {
            var p=new BlockPos(-140,y,-171);
            var read=new HashSet<BlockPos>();
            assertNull(ExitStatus.nearby(p,at->{assertTrue(read.add(at)); return OPEN;}));
            assertEquals(9,read.size());
            for (var exit:read)
                assertEquals(exit,ExitStatus.nearby(p,at->at.equals(exit) ? EXIT : OPEN));
            for (var exit:new BlockPos[]{p.above(),p.below(),p.north(3),p.west().north()})
                assertNull(ExitStatus.nearby(p,at->at.equals(exit) ? EXIT : OPEN));
            assertNull(ExitStatus.nearby(p,at->at.equals(p.west()) || at.equals(p.east(2)) ? EXIT : OPEN));
            assertNull(ExitStatus.nearby(p,at->{
                assertNotEquals(p.west(2),at);
                return at.equals(p.west()) ? CLOSED : OPEN;
            }));
        }
    }

    @Test void statusCannotSupplyEitherFactOrShareItAcrossProfilesAndPlayers() {
        var data=new PrisonData();
        data.verifyProfile("a".repeat(64));
        var id=new NodeLedger.Island("a".repeat(64),KEY);
        var a=UUID.randomUUID();
        var b=UUID.randomUUID();
        var saved=data.save(new CompoundTag(),null);
        assertEquals("unvisited",ExitStatus.answer(data.ledger(),a,id,true,null,Pending.NONE));
        assertEquals("paused",ExitStatus.answer(data.ledger(),b,id,false,null,Pending.NONE));
        assertEquals(saved,data.save(new CompoundTag(),null));
        data.ledger().earn(a,id,VISIT);
        data.ledger().earn(b,id,DISCOVERY);
        saved=data.save(new CompoundTag(),null);
        var reopened=PrisonData.load(saved,null);
        var ledger=reopened.ledger();
        assertEquals("visited",ExitStatus.answer(ledger,a,id,false,null,Pending.NONE));
        assertEquals("discovered",ExitStatus.answer(ledger,b,id,true,"cancelled",Pending.NONE));
        assertEquals("saved_paused",ExitStatus.answer(ledger,b,id,false,null,Pending.NONE));
        assertEquals(saved,reopened.save(new CompoundTag(),null));
        ledger.earn(a,id,DISCOVERY);
        for (boolean detecting:new boolean[]{false,true}) {
            assertEquals("eligible",ExitStatus.answer(ledger,a,id,detecting,null,Pending.NONE));
            assertEquals("held",ExitStatus.answer(ledger,a,id,detecting,"cancelled",Pending.NONE));
            assertEquals("preparing",ExitStatus.answer(ledger,a,id,detecting,"cancelled",Pending.HERE));
        }
        assertEquals("unvisited",ExitStatus.answer(ledger,a,new NodeLedger.Island("b".repeat(64),KEY),true,"cancelled",Pending.HERE));
        assertFalse(ledger.eligible(b,id));
    }

    @Test void unrelatedPendingTripPreventsConflictingMovementInstructions() {
        var door=new BlockPos(-140,73,-171);
        assertEquals(Pending.NONE,Pending.at(door,false,null));
        assertEquals(Pending.HERE,Pending.at(door,true,door.immutable()));
        assertEquals(Pending.OTHER,Pending.at(door,true,door.above()));
        assertEquals(Pending.OTHER,Pending.at(door,true,null));

        var ledger=new PrisonData().ledger();
        var id=new NodeLedger.Island("a".repeat(64),KEY);
        var visitor=UUID.randomUUID();
        var peer=UUID.randomUUID();
        assertEquals("unvisited_pending",ExitStatus.answer(ledger,visitor,id,true,null,Pending.OTHER));
        assertEquals("paused",ExitStatus.answer(ledger,visitor,id,false,null,Pending.OTHER));
        ledger.earn(visitor,id,VISIT);
        assertEquals("visited_pending",ExitStatus.answer(ledger,visitor,id,true,null,Pending.OTHER));
        ledger.earn(visitor,id,DISCOVERY);
        for (var held:new String[]{null,"busy","capacity","timeout"}) {
            String reply=ExitStatus.answer(ledger,visitor,id,true,held,Pending.OTHER);
            assertEquals("other_pending",ExitStatus.advice(reply,null,true));
        }
        assertEquals("unvisited",ExitStatus.answer(ledger,peer,id,true,null,Pending.NONE));
        assertEquals("eligible",ExitStatus.answer(ledger,visitor,id,true,null,Pending.NONE));
        assertEquals("held",ExitStatus.answer(ledger,visitor,id,true,"busy",Pending.NONE));
    }

    @Test void capacityAdviceRequiresBothPersonalFactsAndTheHeldRefusal() {
        var data=new PrisonData();
        data.verifyProfile("a".repeat(64));
        var id=new NodeLedger.Island("a".repeat(64),KEY);
        var player=UUID.randomUUID();
        var ledger=data.ledger();
        assertEquals("unvisited",ExitStatus.answer(ledger,player,id,true,"capacity",Pending.NONE));
        ledger.earn(player,id,DISCOVERY);
        assertEquals("discovered",ExitStatus.answer(ledger,player,id,true,"capacity",Pending.NONE));
        ledger.earn(player,id,VISIT);
        var saved=data.save(new CompoundTag(),null);
        assertEquals("held_capacity",ExitStatus.answer(ledger,player,id,true,"capacity",Pending.NONE));
        assertEquals("preparing",ExitStatus.answer(ledger,player,id,true,"capacity",Pending.HERE));
        assertEquals("held",ExitStatus.answer(ledger,player,id,true,"busy",Pending.NONE));
        assertEquals("eligible",ExitStatus.answer(ledger,player,id,true,null,Pending.NONE));
        assertEquals("held_capacity",ExitStatus.advice("held_capacity",null,true));
        assertEquals(saved,data.save(new CompoundTag(),null));
    }

    @Test void observedSpawnCanEarnTheSignedVisitWithoutReachingTheCenter() {
        var main=new MainIslands.Main(KEY,-1115,375,-1361,-2344,-34,-2587,114,784,-135);
        var policy=new VisitPolicy(true,64,64);
        assertTrue(VisitSweep.sample(policy,null,new VisitSweep.Position(-831.5,340,-895.5)).touches(main));
        assertFalse(VisitSweep.sample(policy,null,new VisitSweep.Position(-1115,884,-1361)).touches(main));
    }
}
