/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static design.inherent.skyweaveprison.world.LandingColumns.Column;
import static design.inherent.skyweaveprison.world.LandingSearch.*;
import static design.inherent.skyweaveprison.world.LandingSearch.Reason.*;
import static design.inherent.skyweaveprison.world.LandingSearch.Step.*;

class LandingSearchTest {
    @org.junit.jupiter.api.Test void pendingOwnershipKeepsItsCandidateWithoutACompletedVerdict() {
        var main=new MainIslands.Main(new MainIslands.Key(0,0,42),0,70,0,-32,0,-32,32,160,32);
        var search=new LandingSearch(main,LandingPolicy.CENTER);
        var seen=new java.util.ArrayList<LandingColumns.Column>();
        for(int tick=0;tick<3;tick++) {
            var step=search.advance(c->{seen.add(c);return new LandingSearch.Finding(LandingSearch.Reason.OWNERSHIP_PENDING,0);},
                    c->{throw new AssertionError("unexpected area preview");});
            org.junit.jupiter.api.Assertions.assertEquals(LandingSearch.Step.CONTINUE,step.step());
            org.junit.jupiter.api.Assertions.assertEquals(0,search.report().examined());
            org.junit.jupiter.api.Assertions.assertTrue(search.report().ownershipPending());
            org.junit.jupiter.api.Assertions.assertTrue(search.report().total().isEmpty());
        }
        org.junit.jupiter.api.Assertions.assertEquals(1,seen.stream().distinct().count());
        var ready=search.advance(c->{seen.add(c);return new LandingSearch.Finding(LandingSearch.Reason.READY,71);},
                c->{throw new AssertionError("unexpected area preview");});
        org.junit.jupiter.api.Assertions.assertEquals(LandingSearch.Step.FOUND,ready.step());
        org.junit.jupiter.api.Assertions.assertEquals(seen.getFirst(),ready.column());
        org.junit.jupiter.api.Assertions.assertEquals(1,search.report().examined());
        org.junit.jupiter.api.Assertions.assertFalse(search.report().ownershipPending());
        org.junit.jupiter.api.Assertions.assertEquals(java.util.Map.of(LandingSearch.Reason.READY,1),search.report().total());
    }

    private static final String PACK="{\"schema\":1,\"additional_chunks\":3,\"reach\":64}";
    private static final LandingPolicy POLICY=LandingPolicy.parse(PACK);
    private static final Finding DRY=new Finding(READY,104);
    private static final Finding FLOODED=new Finding(WET,103);

    private static MainIslands.Main island(int x,int z,int radius) {
        return new MainIslands.Main(new MainIslands.Key(-1,-1,42),x,80,z,
                x-radius,40,z-radius,x+radius,152,z+radius);
    }

    private static Column chunk(Column point) { return new Column(point.x()>>4,point.z()>>4); }

    @Test void strictLiveBudgetCannotIncreaseTheServerLimit() {
        assertEquals(new LandingPolicy(3,64),POLICY);
        assertEquals(LandingPolicy.CENTER,LandingPolicy.parse(PACK.replace(":3",":0").replace(":64",":0")));
        for (var input:List.of("{}",PACK+" []",PACK.replace(":3",":4"),PACK.replace(":3",":-1"),
                PACK.replace(":1",":2"),PACK.replace(":3",":3.0"),PACK.replace(":64",":true"),
                PACK.replace(":64",":0"),PACK.replace(":64",":31"),PACK.replace(":64",":112"),
                PACK.replace(":64",":\"64\""),PACK.replace(":64",":64,\"schema\":1"),
                PACK.replace("additional_chunks","other"))) {
            assertThrows(IllegalArgumentException.class,()->LandingPolicy.parse(input),input);
        }
    }

    @Test void preservesOriginalSequenceAndNeverConsultsAnotherChunkOnSuccess() {
        for(int i=-16;i<16;i++) {
            var main=island(i,-i-1,100);
            var old=LandingColumns.candidates(main);
            var visited=new ArrayList<Column>();
            var search=new LandingSearch(main,POLICY);
            var result=complete(search,at->{
                visited.add(at);
                return at.equals(old.getLast()) ? DRY : FLOODED;
            },at->fail("unexpected preview"));
            assertEquals(old,visited);
            assertEquals(new Decision(FOUND,old.getLast(),104),result);
            assertEquals(1,search.report().chunks());
            assertEquals((visited.size()+15)/16,search.report().batches());
            assertEquals(Math.min(16,visited.size()),search.report().maxBatchSize());
            assertTrue(search.report().totalNanos()>=search.report().maxBatchNanos());
            assertEquals(search.report().original(),search.report().total());
            assertThrows(IllegalStateException.class,()->search.advance(c->DRY,c->true));
        }
    }

    @Test void dryUntestedColumnInCenterAvoidsAnExtraTicket() {
        var main=island(-1119,-1368,120);
        var dry=new Column(-1105,-1361);
        assertEquals(-140,main.blockX());
        assertEquals(-171,main.blockZ());
        assertFalse(LandingColumns.candidates(main).contains(dry));
        var untouched=new LandingSearch(main,LandingPolicy.CENTER);
        Function<Column,Finding> live=c->c.equals(dry) ? DRY : FLOODED;
        assertEquals(EXHAUSTED,complete(untouched,live,c->fail()).step());
        var search=new LandingSearch(main,POLICY);
        assertEquals(new Decision(FOUND,dry,104),complete(search,live,c->fail()));
        var report=search.report();
        assertEquals(Map.of(WET,report.originalSize()),report.original());
        assertEquals(1,report.chunks());
        assertTrue(report.examined()>report.originalSize());
    }

    @Test void dryPreviewStillNeedsAFreeLiveColumnInTheCorrectFootprint() {
        var main=island(-1119,-1368,100);
        var center=chunk(new Column(main.x(),main.z()));
        var search=new LandingSearch(main,POLICY);
        var previews=new ArrayList<Column>();
        var decisions=new ArrayList<Decision>();
        Column active=center;
        int total=0;
        while (true) {
            Column ready=active;
            var step=search.advance(at->{
                assertEquals(ready,chunk(at));
                if (ready.equals(center)) return FLOODED;
                if (previews.size()==2) return new Finding(OTHER_ISLAND,104);
                return at.equals(previews.getLast()) ? new Finding(OCCUPIED,104) : DRY;
            },at->{
                previews.add(at);
                return previews.size()>1;
            });
            assertTrue(++total<100);
            if (step.step()==CONTINUE) continue;
            decisions.add(step);
            if (step.step()!=PREPARE) break;
            active=chunk(step.column());
            assertEquals(previews.getLast(),step.column());
        }
        assertEquals(List.of(PREPARE,PREPARE,FOUND),decisions.stream().map(Decision::step).toList());
        assertEquals(3,search.report().chunks());
        assertEquals(256,search.report().total().get(WET));
        assertEquals(256,search.report().total().get(OTHER_ISLAND));
        assertEquals(1,search.report().total().get(OCCUPIED));
        assertNotEquals(previews.getLast(),search.report().selected());
        assertEquals(active,chunk(search.report().selected()));
    }

    @Test void exhaustedSearchCannotEscapeTheAcceptedMainOrDuplicateWork() {
        for (int reach:new int[]{16,32,48,64,80,96}) for (int radius:new int[]{0,11,20,50,120}) {
            var main=island(-17,-2,radius);
            var inspected=new HashSet<Column>();
            var previews=new HashSet<Column>();
            var search=new LandingSearch(main,new LandingPolicy(3,reach));
            var end=complete(search,at->{
                assertTrue(inspected.add(at));
                assertTrue(Math.abs(at.x()-main.x())<=Math.min(reach,radius));
                assertTrue(Math.abs(at.z()-main.z())<=Math.min(reach,radius));
                return new Finding(UNSAFE,104);
            },at->{
                assertTrue(previews.add(at));
                return true;
            });
            assertEquals(EXHAUSTED,end.step());
            assertTrue(inspected.size()<=1024 && previews.size()<=3);
            assertEquals(1+previews.size(),search.report().chunks());
            assertEquals(search.report().chunks(),inspected.stream().map(LandingSearchTest::chunk).distinct().count());
            assertNull(search.report().selected());
            assertEquals(Map.of(UNSAFE,inspected.size()),search.report().total());
        }
    }

    // Exercise the signed column ordering seen at the earlier seed-42 island.
    // Terrain findings are synthetic. The dedicated reader must observe its own.
    @Test void freshContactAfterOccupationStartsFromTheSameNegativeCenter() {
        var main=new MainIslands.Main(new MainIslands.Key(-1,-1,42),-1115,390,-1361,
                -1215,300,-1461,-1015,500,-1261);
        var center=new Column(-1115,-1361);
        var initial=new Column(-1051,-1297);
        var next=new Column(-1051,-1298);
        var approved=new LandingSearch(main,POLICY);
        var wanted=new Decision(FOUND,initial,408);
        assertEquals(wanted,complete(approved,at->at.equals(initial)
                ? new Finding(READY,408) : new Finding(BOUNDS,0),initial::equals));
        var before=approved.report();
        assertEquals(List.of(center,initial),before.centers());
        assertEquals(33,before.originalSize());
        assertEquals(257,before.examined());
        assertEquals(3,before.previews());
        assertEquals(20,before.batches());
        assertEquals(Map.of(BOUNDS,256,READY,1),before.total());
        assertThrows(IllegalStateException.class,()->approved.advance(c->fail(),c->fail()));

        var retry=new LandingSearch(main,POLICY);
        var alternate=complete(retry,at->{
            if (chunk(at).equals(chunk(center))) return new Finding(BOUNDS,0);
            if (at.equals(initial)) return new Finding(OCCUPIED,407);
            if (at.equals(next)) return new Finding(READY,408);
            return new Finding(COLLISION,407);
        },initial::equals);
        assertEquals(new Decision(FOUND,next,408),alternate);
        assertEquals(before.centers(),retry.report().centers());
        assertEquals(259,retry.report().examined());
        assertEquals(Map.of(BOUNDS,256,OCCUPIED,1,COLLISION,1,READY,1),retry.report().total());
        assertEquals(before,approved.report());
    }

    @Test void separateTravellersDoNotShareCandidatesOrASelectedLanding() {
        var main=island(32,48,90);
        var a=new LandingSearch(main,POLICY);
        var b=new LandingSearch(main,POLICY);
        var first=a.advance(c->DRY,c->fail());
        var second=b.advance(c->c.equals(first.column()) ? new Finding(OCCUPIED,104) : DRY,c->fail());
        assertEquals(FOUND,first.step());
        assertEquals(FOUND,second.step());
        assertNotEquals(first.column(),second.column());
        assertEquals(Map.of(READY,1),a.report().total());
        assertEquals(Map.of(OCCUPIED,1,READY,1),b.report().total());
        assertThrows(UnsupportedOperationException.class,()->b.report().total().clear());
        assertThrows(UnsupportedOperationException.class,()->b.report().centers().clear());
    }

    @Test void metadataRejectionsNeverRequestTerrain() {
        var search=new LandingSearch(island(3,-6,110),POLICY);
        var probes=new HashSet<Column>();
        var end=complete(search,c->FLOODED,c->{assertTrue(probes.add(c));return false;});
        assertEquals(EXHAUSTED,end.step());
        assertEquals(1,search.report().chunks());
        assertEquals(24,probes.size());
        assertEquals(256,search.report().examined());
    }

    private static final Column HOME=new Column(-1115,-1361);
    private static final Column FAR=new Column(-1051,-1297);

    @Test void anExteriorResultCannotAuthorizeAnAdditionalTicket() {
        var search=new LandingSearch(island(HOME.x(),HOME.z(),120),POLICY);
        Function<Column,Future<Prediction>> wrong=c->CompletableFuture.completedFuture(
                new Prediction(c,true,1,1,MainIslands.PreviewStep.EXTERIOR));
        for (int i=0;i<32 && search.report().pending()==null;i++)
            search.advanceAsync(c->FLOODED,wrong);
        assertNotNull(search.report().pending());
        assertThrows(IllegalStateException.class,()->search.advanceAsync(c->fail(),wrong));
        assertEquals(List.of(HOME),search.report().centers());
        assertNull(search.report().selected());
    }

    @Test void exteriorCanOnlyRankTheFirstTicketAndCannotSkipLiveRejection() throws Exception {
        var main=island(HOME.x(),HOME.z(),120);
        var search=new LandingSearch(main,POLICY,true);
        var provider=new MainIslands.Surface() {
            public boolean belongs(MainIslands.Main owner,int x,int z) { return fail(); }
            @Override public boolean previewsOpening(MainIslands.Main owner,int x,int z,
                                                     Consumer<MainIslands.PreviewStep> entered) {
                entered.accept(MainIslands.PreviewStep.EXTERIOR);
                return new Column(x,z).equals(FAR);
            }
            @Override public boolean previewsDry(MainIslands.Main owner,int x,int z,
                                                 Consumer<MainIslands.PreviewStep> entered) {
                entered.accept(MainIslands.PreviewStep.RIVER);
                return true;
            }
        };
        var jobs=new ArrayList<Future<Prediction>>();
        try (var worker=Executors.newSingleThreadExecutor()) {
            for (int tick=0;tick<100 && search.report().chunks()<3;tick++) {
                var answer=search.advanceAsync(c->FLOODED,c->{
                    var job=Prediction.submit(worker,provider,main,c,search.choosingFirstArea());
                    jobs.add(job);
                    return job;
                });
                if (search.report().pending()!=null) jobs.getLast().get(5,TimeUnit.SECONDS);
                assertNotEquals(FOUND,answer.step());
            }
        }
        var report=search.report();
        assertEquals(3,report.chunks());
        assertEquals(List.of(FAR,HOME),report.centers().subList(0,2));
        // Only six columns across the southeast chunk fit the signed reach.
        assertEquals(6*16+256,report.total().get(WET));
        assertNull(report.selected());
        assertEquals(5,jobs.size());
        assertEquals(List.of("EXTERIOR","EXTERIOR","EXTERIOR","EXTERIOR","RIVER"),
                report.predictions().stream().map(s->s.lastStep().name()).toList());
    }

    @Test void retryRechecksTheDelayedAreaAndNeedsFreshLiveApproval() {
        var main=island(HOME.x(),HOME.z(),120);
        var first=new LandingSearch(main,POLICY,true);
        while (first.choosingFirstArea()) {
            assertNull(first.delayedArea());
            first.advance(c->fail(),FAR::equals);
        }
        first.retire();
        assertEquals(FAR,first.delayedArea());
        var retry=new LandingSearch(main,POLICY,true,first.delayedArea());
        var future=new CompletableFuture<Prediction>();
        assertEquals(CONTINUE,retry.advanceAsync(c->fail(),c->future).step());
        assertEquals(FAR,retry.report().pending());
        assertNull(retry.delayedArea());
        assertEquals(0,retry.report().chunks());
        future.complete(new Prediction(FAR,true,8,17));
        assertEquals(new Decision(PREPARE,FAR,0),retry.advanceAsync(c->fail(),c->fail()));
        assertEquals(1,retry.report().previews());
        assertNull(retry.report().selected());
        var found=complete(retry,c->c.equals(HOME) ? DRY : FLOODED,c->fail());
        assertEquals(HOME,found.column());
        assertEquals(List.of(FAR,HOME),retry.report().centers());
        assertNull(retry.delayedArea());
    }

    @Test void changedPredictionsKeepTheOriginalBudgetAndEveryOpeningCandidate() {
        var main=island(HOME.x(),HOME.z(),120);
        var opening=List.of(HOME,new Column(-1099,-1361),new Column(-1115,-1329),FAR);
        for (var at:opening) {
            var search=new LandingSearch(main,POLICY,true,at);
            var probes=new ArrayList<Column>();
            while (search.choosingFirstArea()) search.advance(c->fail(),c->{probes.add(c);return false;});
            var expected=new ArrayList<>(opening);
            expected.remove(at);
            expected.addFirst(at);
            assertEquals(expected,probes);
            assertEquals(List.of(HOME),search.report().centers());
            assertNull(search.delayedArea());
            assertEquals(EXHAUSTED,complete(search,c->FLOODED,c->false).step());
            assertEquals(24,search.report().previews());
            assertEquals(256,search.report().examined());
        }
    }

    @Test void retryCannotAddAnAreaOrBypassTheVisibleCenter() {
        var main=island(HOME.x(),HOME.z(),120);
        for (var search:List.of(new LandingSearch(main,POLICY,false,FAR),
                new LandingSearch(main,LandingPolicy.CENTER,true,FAR))) {
            assertEquals(HOME,search.advance(c->DRY,c->fail()).column());
            assertNull(search.delayedArea());
        }
        for (var search:List.of(new LandingSearch(main,POLICY,true,new Column(HOME.x()-16,HOME.z())),
                new LandingSearch(island(HOME.x(),HOME.z(),48),POLICY,true,FAR))) {
            assertEquals(HOME,search.advance(c->fail(),c->true).column());
            assertNull(search.delayedArea());
        }
    }

    @Test void changedDryHomeDoesNotSkipAnUntriedRayAfterLiveFailure() {
        var search=new LandingSearch(island(HOME.x(),HOME.z(),120),POLICY,true,FAR);
        var east=new Column(-1099,-1361);
        var probes=new ArrayList<Column>();
        var result=complete(search,c->c.equals(east) ? DRY : FLOODED,c->{
            probes.add(c);
            return !c.equals(FAR);
        });
        assertEquals(List.of(FAR,HOME,east),probes);
        assertEquals(east,result.column());
        assertEquals(List.of(HOME,east),search.report().centers());
    }

    @Test void coldStartSeparatesDryPredictionFromLiveApproval() {
        var main=island(HOME.x(),HOME.z(),120);
        var search=new LandingSearch(main,POLICY,true);
        var probes=List.of(HOME,new Column(-1099,-1361),new Column(-1115,-1329),FAR);
        for (int i=0;i<probes.size();i++) {
            assertTrue(search.choosingFirstArea());
            var next=probes.get(i);
            var decision=search.advance(c->fail("terrain before ticket"),c->{
                assertEquals(next,c);
                return c.equals(FAR);
            });
            var report=search.report();
            assertEquals(i+1,report.batches());
            assertEquals(i+1,report.previews());
            assertEquals(new Hint(next,i==3),report.priority().getLast());
            assertEquals(i==3 ? 1 : 0,report.chunks());
            assertEquals(i==3 ? PREPARE : CONTINUE,decision.step());
            assertNull(report.selected());
            assertEquals(0,report.examined());
            assertTrue(report.original().isEmpty());
        }
        assertFalse(search.choosingFirstArea());
        assertEquals(List.of(FAR),search.report().centers());
        var alternate=new Column(-1051,-1298);
        var found=search.advance(c->{
            assertEquals(chunk(FAR),chunk(c));
            if (c.equals(FAR)) return new Finding(OCCUPIED,103);
            if (c.equals(alternate)) return DRY;
            return new Finding(COLLISION,103);
        },c->fail("new preview before exhaustion"));
        assertEquals(new Decision(FOUND,alternate,104),found);
        var report=search.report();
        assertEquals(Map.of(OCCUPIED,1,COLLISION,1,READY,1),report.total());
        assertEquals(33,report.originalSize());
        assertEquals(5,report.batches());
        assertTrue(report.original().isEmpty());
        assertThrows(UnsupportedOperationException.class,()->report.priority().clear());
    }

    @Test void coldMissCanFindAnEditedFloorInTheOriginalOrExpandedCenter() {
        var main=island(HOME.x(),HOME.z(),120);
        for (var floor:List.of(HOME,new Column(-1105,-1361))) {
            var search=new LandingSearch(main,POLICY,true);
            var seen=new HashSet<Column>();
            var found=complete(search,c->{
                assertTrue(seen.add(c));
                assertEquals(chunk(search.report().centers().getLast()),chunk(c));
                return c.equals(floor) ? DRY : FLOODED;
            },FAR::equals);
            assertEquals(floor,found.column());
            var report=search.report();
            assertEquals(List.of(FAR,HOME),report.centers());
            assertEquals(floor.equals(HOME) ? Map.of(READY,1) : Map.of(WET,33),report.original());
            assertEquals(4,report.previews());
            assertEquals(seen.size(),report.examined());
        }
    }

    @Test void noExtraAreaNeverStartsWithMetadata() {
        var main=island(-10,-10,120);
        for (var policy:List.of(LandingPolicy.CENTER,new LandingPolicy(0,64))) {
            var search=new LandingSearch(main,policy,true);
            assertFalse(search.choosingFirstArea());
            assertEquals(FOUND,search.advance(c->DRY,c->fail()).step());
            assertEquals(0,search.report().previews());
        }
    }

    @Test void dryCenterWinsAndMissingDryHintsCannotHoldUpTheFirstTicket() {
        for (boolean dry:List.of(true,false)) {
            var search=new LandingSearch(island(HOME.x(),HOME.z(),120),POLICY,true);
            var found=complete(search,c->DRY,c->dry);
            assertEquals(HOME,found.column());
            assertEquals(dry ? 1 : 4,search.report().previews());
            assertEquals(dry ? 2 : 5,search.report().batches());
            assertEquals(Map.of(READY,1),search.report().original());
        }
    }

    @Test void timedOutFourthPreviewCannotPromoteOrCompleteASecondContact() throws Exception {
        var owner=island(-1115,-1361,120);
        var home=new Column(owner.x(),owner.z());
        var southeast=new Column(owner.x()+64,owner.z()+64);
        var expired=new LandingSearch(owner,POLICY,true);
        var started=new CountDownLatch(1);
        var release=new CountDownLatch(1);
        var calls=new ArrayList<Column>();
        var provider=new MainIslands.Surface() {
            public boolean belongs(MainIslands.Main main,int x,int z) { return fail(); }
            @Override public boolean previewsDry(MainIslands.Main main,int x,int z,Consumer<MainIslands.PreviewStep> entered) {
                calls.add(new Column(x,z));
                entered.accept(MainIslands.PreviewStep.OWNER);
                if (calls.size()!=4) return false;
                entered.accept(MainIslands.PreviewStep.COLUMN);
                started.countDown();
                try { assertTrue(release.await(5,TimeUnit.SECONDS)); }
                catch (InterruptedException e) { throw new AssertionError(e); }
                entered.accept(MainIslands.PreviewStep.RIVER);
                return true;
            }
        };
        try (var worker=Executors.newSingleThreadExecutor()) {
            var futures=new ArrayList<Future<Prediction>>();
            Function<Column,Future<Prediction>> submit=c->{
                var job=Prediction.submit(worker,provider,owner,c,true);
                futures.add(job);
                return job;
            };
            try {
                for (int i=0;i<4;i++) {
                    assertEquals(CONTINUE,expired.advanceAsync(c->fail(),submit).step());
                    if (i<3) assertFalse(futures.get(i).get(5,TimeUnit.SECONDS).dry());
                }
                assertTrue(started.await(5,TimeUnit.SECONDS));
                assertEquals(MainIslands.PreviewStep.COLUMN,expired.previewStep());
                assertEquals(southeast,expired.report().pending());
                assertNull(expired.delayedArea());
                expired.retire();
                assertTrue(futures.get(3).isCancelled());
                var fresh=new LandingSearch(owner,POLICY,true,expired.delayedArea());
                fresh.advanceAsync(c->fail(),submit);
                assertEquals(home,fresh.report().pending());
                assertEquals("queued",fresh.previewStage());
                assertEquals(MainIslands.PreviewStep.DISPATCH,fresh.previewStep());
                release.countDown();
                assertFalse(futures.get(4).get(5,TimeUnit.SECONDS).dry());
                assertEquals(List.of(home,new Column(-1099,-1361),new Column(-1115,-1329),southeast,home),calls);
                assertNull(expired.previewStep());
                assertEquals(3,expired.report().predictions().size());
                assertEquals(MainIslands.PreviewStep.OWNER,fresh.previewStep());
                assertEquals(CONTINUE,fresh.advanceAsync(c->fail(),submit).step());
                assertEquals(new Column(-1099,-1361),fresh.report().pending());
                assertEquals(0,fresh.report().chunks());
                fresh.retire();
            } finally { release.countDown(); }
        }
    }

    @Test void providerRunsOffThreadAndRetirementDiscardsLateMetadata() throws Exception {
        var owner=island(-1115,-1361,120);
        var cursor=new LandingSearch(owner,POLICY,true);
        var start=new CountDownLatch(1);
        var release=new CountDownLatch(1);
        var finished=new CountDownLatch(1);
        var caller=Thread.currentThread();
        var calls=new AtomicInteger();
        MainIslands.Surface provider=new MainIslands.Surface() {
            public boolean belongs(MainIslands.Main main,int x,int z) { return fail(); }
            public boolean previewsDry(MainIslands.Main main,int x,int z) {
                assertNotSame(caller,Thread.currentThread());
                assertEquals(owner,main);
                assertEquals(new Column(-1115,-1361),new Column(x,z));
                calls.incrementAndGet();
                start.countDown();
                try { return release.await(5,TimeUnit.SECONDS); }
                catch (InterruptedException error) { throw new AssertionError(error); }
                finally { finished.countDown(); }
            }
        };
        try (var worker=Executors.newSingleThreadExecutor()) {
            try {
                assertEquals(CONTINUE,cursor.advanceAsync(c->fail(),c->Prediction.submit(worker,provider,owner,c,true)).step());
                assertTrue(start.await(5,TimeUnit.SECONDS));
                assertTrue(cursor.waitingForPreview());
                assertEquals("running",cursor.previewStage());
                var waiting=cursor.report();
                assertEquals(new Column(-1115,-1361),waiting.pending());
                assertEquals(1,waiting.batches());
                assertEquals(1,waiting.previews());
                assertEquals(0,waiting.chunks());
                for (int i=0;i<100;i++) assertEquals(CONTINUE,cursor.advanceAsync(c->fail(),c->fail()).step());
                assertEquals(waiting,cursor.report());
                cursor.retire();
                assertFalse(cursor.waitingForPreview());
                assertEquals("cancelled",cursor.previewStage());
                release.countDown();
                assertTrue(finished.await(5,TimeUnit.SECONDS));
                assertThrows(IllegalStateException.class,()->cursor.advanceAsync(c->fail(),c->fail()));
                assertEquals(waiting,cursor.report());
            } finally { release.countDown(); }
        }
        var target=new Column(owner.x(),owner.z());
        var inline=Prediction.submit(Runnable::run,provider,owner,target,true);
        assertEquals(Future.State.FAILED,inline.state());
        assertInstanceOf(IllegalStateException.class,inline.exceptionNow());
        assertEquals(1,calls.get());
    }

    @Test void cancelledSearchReleasesQueueCapacityBeforeTheRunningPreviewFinishes() throws Exception {
        var owner=island(-1115,-1361,120);
        var provider=new MainIslands.Surface() {
            public boolean belongs(MainIslands.Main main,int x,int z) { return fail(); }
            public boolean previewsDry(MainIslands.Main main,int x,int z) { return true; }
        };
        var release=new CountDownLatch(1);
        var started=new CountDownLatch(1);
        try (var worker=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(4))) {
            try {
                worker.submit(()->{
                    started.countDown();
                    return release.await(10,TimeUnit.SECONDS);
                });
                assertTrue(started.await(5,TimeUnit.SECONDS));
                var queued=new ArrayList<LandingSearch>();
                for (int i=0;i<4;i++) {
                    var search=new LandingSearch(owner,POLICY,true);
                    search.advanceAsync(c->fail(),c->Prediction.submit(worker,provider,owner,c,true));
                    assertEquals("queued",search.previewStage());
                    queued.add(search);
                }
                assertEquals(4,worker.getQueue().size());
                assertThrows(RejectedExecutionException.class,()->Prediction.submit(worker,provider,owner,
                        new Column(owner.x(),owner.z()),true));
                queued.get(1).retire();
                assertEquals(3,worker.getQueue().size(),"retired work still blocks the queue");
                var replacement=new LandingSearch(owner,POLICY,true);
                replacement.advanceAsync(c->fail(),c->Prediction.submit(worker,provider,owner,c,true));
                assertEquals(4,worker.getQueue().size());
                release.countDown();
                worker.shutdown();
                assertTrue(worker.awaitTermination(5,TimeUnit.SECONDS));
                assertThrows(IllegalStateException.class,()->queued.get(1).advanceAsync(c->fail(),c->fail()));
                queued.set(1,replacement);
                for (var active:queued) {
                    assertEquals("returned",active.previewStage());
                    assertFalse(active.waitingForPreview());
                    assertEquals(PREPARE,active.advanceAsync(c->fail(),c->fail()).step());
                    assertEquals("idle",active.previewStage());
                    assertEquals(1,active.report().chunks());
                    assertEquals(0,active.report().examined());
                }
            } finally { release.countDown(); }
        }
    }

    @Test void cancelledQueuedPreviewNeverCallsProviderAndFailuresCannotIssueTickets() {
        var owner=island(15,15,100);
        var queue=new ArrayDeque<Runnable>();
        var cursor=new LandingSearch(owner,POLICY,true);
        var calls=new AtomicInteger();
        var provider=new MainIslands.Surface() {
            public boolean belongs(MainIslands.Main main,int x,int z) { return fail(); }
            public boolean previewsDry(MainIslands.Main main,int x,int z) { calls.incrementAndGet(); return true; }
        };
        cursor.advanceAsync(c->fail(),c->Prediction.submit(queue::add,provider,owner,c,true));
        cursor.retire();
        queue.remove().run();
        assertEquals(0,calls.get());
        for (boolean exception:List.of(true,false)) {
            var search=new LandingSearch(owner,POLICY,true);
            search.advanceAsync(c->fail(),c->exception ? CompletableFuture.failedFuture(new IllegalStateException())
                    : CompletableFuture.completedFuture(new Prediction(new Column(99,99),true,1,1)));
            assertThrows(RuntimeException.class,()->search.advanceAsync(c->fail(),c->fail()));
            search.retire();
            assertEquals(0,search.report().chunks());
            assertTrue(search.report().predictions().isEmpty());
        }
    }

    @Test void coldMissUsesTheCurrentTicksSubmissionButNeverConsumesTwoAnswers() {
        var cursor=new LandingSearch(island(HOME.x(),HOME.z(),120),POLICY,true);
        var order=List.of(HOME,new Column(-1099,-1361),new Column(-1115,-1329),FAR);
        var submissions=new ArrayList<Column>();
        for (int tick=1;tick<=4;tick++) {
            var step=cursor.advanceAsync(c->fail("premature inspection"),c->{
                submissions.add(c);
                return CompletableFuture.completedFuture(new Prediction(c,c.equals(FAR),1,2));
            });
            assertEquals(CONTINUE,step.step());
            var status=cursor.report();
            assertEquals(order.subList(0,tick),submissions);
            assertEquals(order.get(tick-1),status.pending());
            assertEquals(tick,status.previews());
            assertEquals(tick,status.batches());
            assertEquals(tick-1,status.predictions().size());
            assertEquals(0,status.chunks());
            assertEquals("returned",cursor.previewStage());
        }
        assertEquals(new Decision(PREPARE,FAR,0),cursor.advanceAsync(c->fail(),c->fail()));
        assertEquals(4,cursor.report().batches());
        assertEquals(0,cursor.report().examined());
        assertEquals(FAR,cursor.delayedArea());
    }

    @Test void cancellationBetweenTheMissAndTheNextAnswerRetiresOnlyTheNewJob() {
        var cursor=new LandingSearch(island(HOME.x(),HOME.z(),120),POLICY,true);
        var first=new CompletableFuture<Prediction>();
        var second=new CompletableFuture<Prediction>();
        cursor.advanceAsync(c->fail(),c->first);
        for (int tick=0;tick<8;tick++)
            assertEquals(CONTINUE,cursor.advanceAsync(c->fail(),c->fail()).step());
        first.complete(new Prediction(HOME,false,9,19));
        assertEquals(CONTINUE,cursor.advanceAsync(c->fail(),c->second).step());
        var before=cursor.report();
        assertEquals(new Column(-1099,-1361),before.pending());
        assertEquals(List.of(first.resultNow()),before.predictions());
        assertEquals(0,before.chunks());
        cursor.retire();
        assertTrue(second.isCancelled());
        assertFalse(first.isCancelled());
        assertEquals(before,cursor.report());
        assertNull(cursor.delayedArea());
    }

    @Test void everyOutwardMissCanAdvanceUnderTheOriginalContactDeadline() {
        // Even when all terrain is immediately ready, splitting each
        // rejection and the next submission across ticks can exhaust a trip.
        var cursor=new LandingSearch(island(-16,-1,120),POLICY,true);
        var attempts=new AtomicInteger();
        for (int tick=1;tick<=101;tick++) {
            var calls=new AtomicInteger();
            var reads=new AtomicInteger();
            var step=cursor.advanceAsync(c->{
                assertTrue(reads.incrementAndGet()<=16);
                return FLOODED;
            },c->{
                assertEquals(1,calls.incrementAndGet());
                int index=attempts.incrementAndGet();
                return CompletableFuture.completedFuture(new Prediction(c,index>=22,1,2));
            });
            if (step.step()!=EXHAUSTED) continue;
            var result=cursor.report();
            assertEquals(24,result.previews());
            assertEquals(24,result.predictions().size());
            assertEquals(4,result.chunks());
            assertEquals(1024,result.examined());
            assertNull(result.selected());
            return;
        }
        fail("exhaustion should fit without extending the deadline");
    }

    @Test void deferredPredictionsPreserveColdAndWarmSearchOrderAndBudgets() {
        var owner=island(-1115,-1361,120);
        for (boolean cold:List.of(true,false)) for (int success:List.of(1,4,9,25)) {
            var sync=new LandingSearch(owner,POLICY,cold);
            var async=new LandingSearch(owner,POLICY,cold);
            var expected=new ArrayList<Column>();
            var observed=new ArrayList<Column>();
            var rays=new ArrayList<Column>();
            Decision decision;
            do {
                decision=sync.advance(c->{expected.add(c);return FLOODED;},c->{rays.add(c);return rays.size()==success;});
            } while (decision.step()!=EXHAUSTED);
            var jobs=new ArrayList<Column>();
            do {
                decision=async.advanceAsync(c->{observed.add(c);return FLOODED;},c->{
                    jobs.add(c);
                    return CompletableFuture.completedFuture(new Prediction(c,jobs.size()==success,17,31));
                });
                if (async.report().pending()!=null) assertEquals(CONTINUE,decision.step());
                assertTrue(async.report().batches()<120);
            } while (decision.step()!=EXHAUSTED);
            var actual=async.report();
            assertEquals(rays,jobs);
            assertEquals(expected,observed);
            assertEquals(sync.report().priority(),actual.priority());
            assertEquals(sync.report().centers(),actual.centers());
            assertEquals(sync.report().batches(),actual.batches());
            assertEquals(sync.report().previews(),actual.previews());
            assertEquals(jobs,actual.predictions().stream().map(Prediction::column).toList());
            assertTrue(actual.previews()<=24 && actual.chunks()<=4 && actual.examined()<=1024);
            assertNull(actual.pending());
        }
    }

    @Test void priorityAndRemainingAreasShareTheSameLimitsAcrossClippedBounds() {
        for (int reach:new int[]{16,32,48,64,80,96}) for (int radius:new int[]{0,20,60,120})
            for (int extra=1;extra<=3;extra++) for (int dryAfter:new int[]{0,1,3,5,25}) {
                var main=island(-17,-2,radius);
                var search=new LandingSearch(main,new LandingPolicy(extra,reach),true);
                var inspected=new HashSet<Column>();
                var previews=new HashSet<Column>();
                var finalStep=complete(search,c->{
                    assertTrue(inspected.add(c));
                    assertEquals(chunk(search.report().centers().getLast()),chunk(c));
                    return FLOODED;
                },c->{
                    assertTrue(previews.add(c));
                    assertTrue(Math.max(Math.abs(c.x()+17),Math.abs(c.z()+2))<=Math.min(radius,reach));
                    return previews.size()>dryAfter;
                });
                var report=search.report();
                assertEquals(EXHAUSTED,finalStep.step());
                assertTrue(report.chunks()<=1+extra && report.centers().contains(new Column(-17,-2)));
                assertTrue(previews.size()<=report.previews() && report.previews()<=24);
                assertTrue(report.priority().size()<=4 && report.examined()<=1024);
                assertEquals(report.originalSize(),report.original().get(WET));
                assertEquals(inspected.size(),report.examined());
                assertEquals(report.chunks(),inspected.stream().map(LandingSearchTest::chunk).distinct().count());
                assertNull(report.selected());
            }
    }

    private static Decision complete(LandingSearch search,Function<Column,Finding> inspect,Predicate<Column> preview) {
        for(int tick=0;tick<100;tick++) {
            var reads=new AtomicInteger();
            var probes=new AtomicInteger();
            var decision=search.advance(c->{
                assertTrue(reads.incrementAndGet()<=16);
                return inspect.apply(c);
            },c->{
                assertEquals(1,probes.incrementAndGet());
                return preview.test(c);
            });
            if (decision.step()!=CONTINUE && decision.step()!=PREPARE) return decision;
        }
        return fail("Search exceeded preparation deadline even with immediate availability");
    }
}
