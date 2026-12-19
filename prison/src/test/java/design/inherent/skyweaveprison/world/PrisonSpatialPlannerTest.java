package design.inherent.skyweaveprison.world;

import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.Material.*;

class PrisonSpatialPlannerTest {
    @Test void admittedLayoutOneRetainsItsFrozenGeometryAndContracts() throws Exception {
        var expected=List.of(
            "aea87be0d85386d549711079a354582346195091ae3967678079425bd58b1552",
            "3ce94eb71fca778fbe83594c90524030c668f33bf5568d8c589a45b83257f406",
            "c7e299131cbbfff3b7454a91eeecb57541a403dee79d070419d2b5cfb217e543",
            "61e228c625aaf42ebe7438356ed9ba665057cc5274007884024a27ac57a0bbd2",
            "4a6f41b26fe4dc2416649e63efbb82694e2ee0ce9613bb146000a5fb6f4a009c",
            "abdbabcd7ef13dac1b3bb5a7f04773310c267736cf8ee21ca95f618882a353f2");
        int index=0;
        for(long seed:new long[]{0,42,Long.MIN_VALUE})for(int x:new int[]{-1,0}) {
            var p=new PrisonSpatialPlanner(seed,1).planLocal(x,0);
            String value=p.hall()+"|"+p.quarterTurns()+"|"+p.boundaries()+"|"+new TreeMap<>(p.anchors())+"|"+p.structure().volumes();
            var actual=HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            assertEquals(expected.get(index++),actual,"Frozen admitted layout1: "+seed+","+x);
        }
        assertThrows(IllegalArgumentException.class,()->new PrisonSpatialPlanner(42,0));
        assertThrows(IllegalArgumentException.class,()->new PrisonSpatialPlanner(42,3));
    }
    @Test void inhabitedRevisionHasConnectedCellsGalleriesDetoursAndAMiddleHeight() {
        var detours=new HashSet<String>();
        for(long seed:new long[]{0,1,42,Long.MIN_VALUE}) {
            var planner=new PrisonSpatialPlanner(seed,2);var result=planner.planLocal(0,0);
            assertEquals(16,result.structure().volumes().stream().filter(v->v.id().startsWith("cell_west_room_")
                ||v.id().startsWith("cell_east_room_")).count());
            assertEquals(80,result.anchors().get("hall_middle").y());
            for(var point:result.anchors().values())assertTrue(result.structure().standable(point),"Blocked revision2 anchor "+point);
            assertReachable(result);
            assertFlight(result.structure(),result.anchors().get("dense_lower"),result.anchors().get("dense_upper"),32);
            assertFlight(result.structure(),result.anchors().get("hall_stair_lower"),result.anchors().get("hall_stair_upper"),48);
            assertEquals(new PrisonSpatialPlanner(seed,1).planLocal(0,0).boundaries(),result.boundaries());
            int x=96,z=192;
            for(int turn=0;turn<result.quarterTurns();turn++){int next=255-z;z=x;x=next;}
            detours.add(result.structure().materialAt(x,48,z).toString());
        }
        assertTrue(detours.size()>1,"The seeded interstitial alternatives must change actual occupancy");
    }
    private static PrisonSpatialPlan.Box box(int x,int y,int z,int w,int h,int d) {
        return new PrisonSpatialPlan.Box(x,y,z,x+w,y+h,z+d);
    }
    private static PrisonSpatialPlan.Volume volume(String id,PrisonSpatialPlan.Box box,
                                                   PrisonSpatialPlan.Material material,int priority) {
        return new PrisonSpatialPlan.Volume(id,box,material,priority);
    }
    @Test void explicitVoidOwnershipAndRoutePrecedenceDoNotDependOnInputOrder() {
        var bounds=box(-16,0,-16,32,32,32);
        var volumes=new ArrayList<>(List.of(volume("mass",bounds,WALL,10),
                volume("void",box(-8,4,-8,16,24,16),AIR,20),
                volume("bridge",box(-8,12,-2,16,1,3),FLOOR,50)));
        var a=new PrisonSpatialPlan(bounds,volumes);Collections.reverse(volumes);
        var b=new PrisonSpatialPlan(bounds,volumes);volumes.clear();
        assertEquals(AIR,a.materialAt(0,8,0));assertEquals(FLOOR,a.materialAt(0,12,0));
        assertEquals(WALL,a.materialAt(10,12,0));assertEquals(UNOWNED,a.materialAt(16,12,0));
        assertEquals(a.volumes(),b.volumes());
        assertEquals(List.of(new PrisonSpatialPlan.Run(0,4,WALL),new PrisonSpatialPlan.Run(4,12,AIR),
                new PrisonSpatialPlan.Run(12,13,FLOOR),new PrisonSpatialPlan.Run(13,28,AIR),
                new PrisonSpatialPlan.Run(28,32,WALL)),a.column(0,0));
        assertEquals(32,a.topSolid(0,0));
        assertThrows(UnsupportedOperationException.class,()->a.volumes().clear());
    }
    @Test void invalidOrAmbiguousVolumesRefuseInsteadOfChoosingAnAccidentalWriteOrder() {
        var bounds=box(0,0,0,32,32,32);
        var a=volume("a",box(0,0,0,16,16,16),WALL,10);
        assertThrows(IllegalArgumentException.class,()->new PrisonSpatialPlan(bounds,List.of(a,
                volume("b",box(8,0,0,16,16,16),AIR,10))));
        assertThrows(IllegalArgumentException.class,()->new PrisonSpatialPlan(bounds,List.of(a,a)));
        assertThrows(IllegalArgumentException.class,()->new PrisonSpatialPlan(bounds,List.of(
                volume("outside",box(-1,0,0,16,16,16),WALL,10))));
        assertThrows(IllegalArgumentException.class,()->new PrisonSpatialPlan(bounds,List.of()));
        assertThrows(IllegalArgumentException.class,()->new PrisonSpatialPlan(box(0,0,0,513,32,32),List.of(a)));
        assertThrows(IllegalArgumentException.class,()->volume("unowned",bounds,UNOWNED,0));
        assertThrows(IllegalArgumentException.class,()->box(Integer.MAX_VALUE,0,0,1,1,1));
    }
    @Test void everyDistrictContainsBothScalesAndSeveralActuallyDistinctElevations() {
        var dimensions=new HashSet<PrisonSpatialPlanner.Dimensions>();
        for (long seed : new long[]{0,1,42,Long.MIN_VALUE}) for (int x=-1;x<=0;x++) {
            var result=new PrisonSpatialPlanner(seed).plan(x,-1);dimensions.add(result.hall());
            assertTrue(result.hall().clearWidth()>=65);assertTrue(result.hall().clearHeight()>=97);
            assertTrue(result.structure().volumes().size()<2048);
            assertTrue(result.structure().volumes().stream().anyMatch(v->v.id().startsWith("cell_block_void_")));
            assertEquals(Set.of(16,32,48,96),new HashSet<>(result.anchors().values().stream().map(PrisonSpatialPlan.Point::y).toList()));
            for (var anchor : result.anchors().entrySet())
                assertTrue(result.structure().standable(anchor.getValue()),()->"Blocked "+seed+" "+anchor);
        }
        assertTrue(dimensions.size()>1,"Seed/coordinate fields must change actual hall dimensions");
    }
    private static PrisonSpatialPlanner.Edge edge(PrisonSpatialPlanner.Result plan,PrisonSpatialPlanner.Side side) {
        return plan.boundaries().stream().filter(b->b.side()==side).findFirst().orElseThrow().edge();
    }
    @Test void independentNeighborsAgreeOnFullBorderGeometryAcrossZeroAndNegativeCoordinates() {
        for (int revision=1;revision<=2;revision++) for (int x=-2;x<=0;x++) for (int z=-1;z<=0;z++) {
            var planner=new PrisonSpatialPlanner(42,revision);var a=planner.plan(x,z);
            var east=new PrisonSpatialPlanner(42,revision).plan(x+1,z);
            var south=new PrisonSpatialPlanner(42,revision).plan(x,z+1);
            assertEquals(edge(a,PrisonSpatialPlanner.Side.EAST),edge(east,PrisonSpatialPlanner.Side.WEST));
            assertEquals(edge(a,PrisonSpatialPlanner.Side.SOUTH),edge(south,PrisonSpatialPlanner.Side.NORTH));
            int borderX=(x+1)*256,borderZ=(z+1)*256;
            for (int along=0;along<256;along++) for (int y=0;y<192;y++) {
                assertEquals(a.structure().materialAt(borderX-1,y,z*256+along),east.structure().materialAt(borderX,y,z*256+along));
                assertEquals(a.structure().materialAt(x*256+along,y,borderZ-1),south.structure().materialAt(x*256+along,y,borderZ));
            }
        }
    }
    @Test void directSamplesColumnRunsHeightsAndChunkEmissionDescribeTheSameFinalGeometry() {
        var plan=new PrisonSpatialPlanner(42).plan(-1,0).structure();
        for (int chunkX : new int[]{-16,-12,-8,-4,-1}) for (int chunkZ : new int[]{0,4,8,12,15}) {
            var emitted=new HashMap<PrisonSpatialPlan.Point,PrisonSpatialPlan.Material>();
            plan.emitChunk(chunkX,chunkZ,(x,z,from,to,material)->{
                assertEquals(chunkX,Math.floorDiv(x,16));assertEquals(chunkZ,Math.floorDiv(z,16));
                for (int y=from;y<to;y++) assertNull(emitted.put(new PrisonSpatialPlan.Point(x,y,z),material),"Duplicate write");
            });
            for (int x=chunkX*16;x<chunkX*16+16;x++) for (int z=chunkZ*16;z<chunkZ*16+16;z++) {
                int top=0;
                for (int y=0;y<192;y++) {
                    var material=plan.materialAt(x,y,z);
                    assertEquals(material,emitted.getOrDefault(new PrisonSpatialPlan.Point(x,y,z),UNOWNED));
                    if (material.solid()) top=y+1;
                }
                assertEquals(top,plan.topSolid(x,z));
            }
        }
        plan.emitChunk(Integer.MAX_VALUE,0,(x,z,from,to,m)->fail("Outside chunk produced output"));
    }
    @Test void stairsProvideEveryUnitRiseAndActualTwoBlockHeadroom() {
        for (long seed : new long[]{0,42}) {
            var result=new PrisonSpatialPlanner(seed).plan(-1,-1);var plan=result.structure();
            var start=result.anchors().get("dense_lower");
            var end=result.anchors().get("dense_upper");
            assertFlight(plan,start,end,32);
            assertFlight(plan,result.anchors().get("hall_stair_lower"),result.anchors().get("hall_stair_upper"),48);
        }
    }
    private static void assertFlight(PrisonSpatialPlan plan,PrisonSpatialPlan.Point start,PrisonSpatialPlan.Point end,int rise) {
        int dx=(end.x()-start.x())/rise,dz=(end.z()-start.z())/rise;
        assertEquals(1,Math.abs(dx)+Math.abs(dz));assertEquals(rise,end.y()-start.y());
        for (int i=0;i<=rise;i++) assertTrue(plan.standable(new PrisonSpatialPlan.Point(start.x()+dx*i,start.y()+i,start.z()+dz*i)),"Stair obstruction "+i);
    }
    @Test void localPlansPreserveWorldContentWhileAdmittingThePartiallyVisibleNativeEdge() {
        var planner=new PrisonSpatialPlanner(42);
        for (int x=-1;x<=0;x++) {
            var local=planner.planLocal(x,1);var global=planner.plan(x,1);
            assertEquals(local.quarterTurns(),global.quarterTurns());
            for (int at=0;at<local.structure().volumes().size();at++) {
                var a=local.structure().volumes().get(at);var b=global.structure().volumes().get(at);
                assertEquals(a.id(),b.id());assertEquals(a.box().shifted(x*256,0,256),b.box());
            }
        }
        for (int edge : new int[]{-117188,117187}) assertEquals(0,planner.planLocal(edge,edge).structure().bounds().minX());
        assertThrows(IllegalArgumentException.class,()->planner.planLocal(-117189,0));
        assertThrows(IllegalArgumentException.class,()->planner.planLocal(117188,0));
    }
    @Test void internalCompositionVariesOrientationWithoutChangingWorldFacingBorderContracts() {
        var turns=new HashSet<Integer>();
        for (int seed=0;seed<32;seed++) {
            var result=new PrisonSpatialPlanner(seed).planLocal(0,0);turns.add(result.quarterTurns());
            assertTrue(result.structure().volumes().stream().anyMatch(v->v.material()==LIGHT));
        }
        assertEquals(Set.of(0,1,2,3),turns);
    }
    @Test void floorGraphConnectsBoundaryDenseAndHighGalleryAnchorsWithoutFlying() {
        for (long seed : new long[]{0,42,Long.MIN_VALUE})
            assertReachable(new PrisonSpatialPlanner(seed).plan(0,0));
    }
    private static void assertReachable(PrisonSpatialPlanner.Result result) {
        var plan=result.structure();
        var start=result.anchors().get("dense_lower");
        var seen=new HashSet<PrisonSpatialPlan.Point>();var queue=new ArrayDeque<PrisonSpatialPlan.Point>();
        seen.add(start);queue.add(start);
        while (!queue.isEmpty()) {
            var p=queue.removeFirst();
            for (int[] delta : new int[][]{{1,0},{-1,0},{0,1},{0,-1}}) for (int dy=-1;dy<=1;dy++) {
                var next=new PrisonSpatialPlan.Point(p.x()+delta[0],p.y()+dy,p.z()+delta[1]);
                // A rising step also needs clearance above the old floor while crossing its edge.
                if (dy>0 && plan.materialAt(p.x(),p.y()+3,p.z()).solid()) continue;
                if (dy<0 && plan.materialAt(next.x(),next.y()+3,next.z()).solid()) continue;
                if (next.x()<0 || next.x()>=256 || next.z()<0 || next.z()>=256 || next.y()<0 || next.y()>=191) continue;
                if (!seen.contains(next) && plan.standable(next)) { seen.add(next);queue.addLast(next); }
            }
            assertTrue(seen.size()<200_000,"Finite walking proof exceeded prototype traversal budget");
        }
        for (var anchor : result.anchors().entrySet()) assertTrue(seen.contains(anchor.getValue()),()->"Disconnected "+anchor.getKey());
        for (var boundary : result.boundaries()) {
            var e=boundary.edge();
            int x=e.axis()==PrisonSpatialPlanner.Axis.X?(boundary.side()==PrisonSpatialPlanner.Side.WEST?0:255):e.center();
            int z=e.axis()==PrisonSpatialPlanner.Axis.Z?(boundary.side()==PrisonSpatialPlanner.Side.NORTH?0:255):e.center();
            assertTrue(seen.contains(new PrisonSpatialPlan.Point(x,e.floorY(),z)),()->"Disconnected "+boundary.side());
        }
    }
    @Test void immutablePlansAreStableAcrossRepeatedParallelAndReorderedQueries() throws Exception {
        var planner=new PrisonSpatialPlanner(99);var expected=planner.plan(-1,0);
        try (var executor=Executors.newFixedThreadPool(2)) {
            var calls=new ArrayList<Callable<PrisonSpatialPlanner.Result>>();
            for (int i=0;i<4;i++) calls.add(()->planner.plan(-1,0));
            for (var f : executor.invokeAll(calls)) {
                var actual=f.get();assertEquals(expected.structure().volumes(),actual.structure().volumes());
                assertEquals(expected.boundaries(),actual.boundaries());assertEquals(expected.anchors(),actual.anchors());
            }
        }
        assertThrows(UnsupportedOperationException.class,()->expected.anchors().clear());
        assertThrows(UnsupportedOperationException.class,()->expected.boundaries().clear());
        planner.plan(2,1);assertEquals(expected.structure().volumes(),planner.plan(-1,0).structure().volumes());
    }
    @Test void unsupportedCoordinatesRefuseWithoutClampingAndWholeBoundaryDistrictsRemainAdmitted() {
        var planner=new PrisonSpatialPlanner(0);
        assertThrows(IllegalArgumentException.class,()->planner.plan(Integer.MAX_VALUE,0));
        assertThrows(IllegalArgumentException.class,()->planner.plan(117187,0));
        assertThrows(IllegalArgumentException.class,()->planner.plan(-117188,0));
        for (int x : new int[]{-117187,117186}) for (int z : new int[]{-117187,117186})
            assertEquals(4,planner.plan(x,z).boundaries().size());
    }
}
