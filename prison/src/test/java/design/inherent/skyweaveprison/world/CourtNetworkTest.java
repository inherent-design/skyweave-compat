package design.inherent.skyweaveprison.world;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import design.inherent.skyweaveprison.state.GenerationFingerprint;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.Material.*;
import static org.junit.jupiter.api.Assertions.*;

class CourtNetworkTest {
    private static final CourtPolicy POLICY = new CourtPolicy(1,20,20,10,"dndecor:andesite_sheet_metal",
            "createdeco:industrial_iron_catwalk","kaleidoscope_cookery:table_oak",
            "refurbished_furniture:white_basin","refurbished_furniture:white_kitchen_sink","refurbished_furniture:white_toilet");

    @Test void savedPolicyIsStrictAndChangesIdentity() {
        var source = JsonParser.parseString("""
                {"identity":"skyweave_prison:court_network","schema":1,"salt":0,"vertical_offset":32,
                 "wall":"minecraft:stone_bricks","floor":"minecraft:polished_andesite","detail":"minecraft:polished_deepslate",
                 "light":"minecraft:sea_lantern","stairs":"minecraft:stone_brick_stairs"}
                """).getAsJsonObject();
        var policy = CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,POLICY).getOrThrow().getAsJsonObject();
        assertTrue(PrisonSpatialProfile.CODEC.parse(JsonOps.INSTANCE,source).isError());
        source.add("construction",policy);
        var decoded = PrisonSpatialProfile.CODEC.parse(JsonOps.INSTANCE,source).getOrThrow();
        assertEquals(POLICY,decoded.construction().orElseThrow());
        assertEquals(source,PrisonSpatialProfile.CODEC.encodeStart(JsonOps.INSTANCE,decoded).getOrThrow());
        var identity=GenerationFingerprint.of(15,source,"effective");
        assertNotEquals(identity,GenerationFingerprint.of(15,source,"native"));
        policy.addProperty("lamp_interval",8);
        assertNotEquals(identity,GenerationFingerprint.of(15,source,"effective"));
        policy.addProperty("deck","dndecor:iron_catwalk");
        assertTrue(PrisonSpatialProfile.CODEC.parse(JsonOps.INSTANCE,source).isError());
        policy.addProperty("deck",POLICY.deck());
        policy.addProperty("reference_percent",80);
        assertTrue(PrisonSpatialProfile.CODEC.parse(JsonOps.INSTANCE,source).isError());
    }

    private static MainIslands.Main main(int cx,int cz,int x,int z,long seed) {
        return new MainIslands.Main(new MainIslands.Key(cx,cz,seed),x,250,z,x-200,120,z-180,x+200,280,z+180);
    }

    @Test void inactiveAnchorKeepsTheCourtAndLosesOnlyItsExit() {
        var active=main(0,0,1024,1024,123);
        var closed=new MainIslands.Main(active.key(),active.x(),active.y(),active.z(),active.minX(),active.minY(),
                active.minZ(),active.maxX(),active.maxY(),active.maxZ(),null,false);
        var provider=new MainIslands(2048,1,(x,z)->x==0 && z==0?closed:null);
        var district=new CourtNetwork(42,POLICY,provider).plan(0,0);
        var original=new CourtNetwork(42,POLICY,new MainIslands(2048,1,(x,z)->x==0 && z==0?active:null)).plan(0,0);
        var marker=original.sockets().getFirst();
        int x=active.blockX(),z=active.blockZ(),y=marker.exitY();
        assertFalse(provider.accepts(closed));
        assertTrue(district.sockets().isEmpty());
        assertNull(district.socketAt(x,y,z));
        assertEquals(1,district.complexes().size());
        assertEquals(original.crossings(),district.crossings());
        assertEquals(EXIT,original.structure().materialAt(x,y-32,z));
        assertEquals(TRIM,district.structure().materialAt(x,y-32,z));
        assertEquals(original.structure().volumes().stream().filter(v->v.material()!=EXIT).toList(),
                district.structure().volumes().stream().filter(v->!v.id().startsWith("sealed")).toList());
    }

    @Test void immutableWindowsResumeWithoutChargingOnlyMatches() {
        var reads = new AtomicInteger();
        var islands = new MainIslands(1000,1,(x,z)->{
            reads.incrementAndGet();
            return x==0 ? null : main(x,z,x*1000-1,z*1000,90);
        });
        var cursor=islands.query(-1,-1,0,0);
        var first=cursor.read(3);
        assertEquals(3,reads.get());
        assertThrows(UnsupportedOperationException.class,first::clear);
        var results=new HashSet<>(first);
        while (!cursor.done()) results.addAll(cursor.read(2));
        assertEquals(16,reads.get());
        assertEquals(12,results.size());
        assertEquals(-126,first.get(1).blockX());
        assertEquals(-125.125,first.get(1).projectedX());
        assertThrows(IllegalArgumentException.class,()->islands.query(-100000,0,100000,100000));
        assertThrows(IllegalArgumentException.class,()->cursor.read(65));
        assertThrows(IllegalStateException.class,()->new MainIslands(1000,0,
                (x,z)->main(7,3,0,0,0)).query(0,0,0,0).read(1));
    }

    private record At(int x,int y,int z) {
        At step(int dx,int dy,int dz) { return new At(x+dx,y+dy,z+dz); }
    }
    private static class Walk {
        final CourtNetwork network;
        final Map<Long,CourtNetwork.District> cache=new HashMap<>();
        Walk(CourtNetwork network) { this.network=network; }
        CourtNetwork.District district(int x,int z) {
            int i=x>>8,j=z>>8;
            return cache.computeIfAbsent(((long)i<<32)|Integer.toUnsignedLong(j),k->network.plan(i,j));
        }
        PrisonSpatialPlan.Material at(At p) {
            return district(p.x,p.z).structure().materialAt(p.x&255,p.y,p.z&255);
        }
        boolean clear(At p) {
            return at(p).solid() && (at(p.step(0,1,0))==AIR || at(p.step(0,1,0))==EXIT) && at(p.step(0,2,0))==AIR && at(p.step(0,3,0))==AIR;
        }
        // No graph edges, jumps, climbing, air outside the shell or stepping up full blocks.
        Map<At,Integer> distances(At start) {
            return distances(start, -260, 515, -260, 259);
        }
        Map<At,Integer> distances(At start, int minX, int maxX, int minZ, int maxZ) {
            assertTrue(clear(start));
            var queue=new ArrayDeque<At>();
            var distance=new HashMap<At,Integer>();
            queue.add(start); distance.put(start,0);
            while (!queue.isEmpty()) {
                var p=queue.removeFirst();
                for (int dir=0;dir<4;dir++) {
                    int dx=new int[]{0,1,0,-1}[dir], dz=new int[]{-1,0,1,0}[dir];
                    for(int dy=-1;dy<=1;dy++) {
                        var q=p.step(dx,dy,dz);
                        if (q.x < minX || q.x > maxX || q.z < minZ || q.z > maxZ || distance.containsKey(q)) continue;
                        if (dy>0 && at(q)!=STAIR_NORTH.rotated(dir)) continue;
                        if (dy<0 && at(p)!=STAIR_SOUTH.rotated(dir)) continue;
                        if (!clear(q)) continue;
                        queue.add(q); distance.put(q,distance.get(p)+1);
                    }
                }
            }
            return distance;
        }
    }

    @Test void threeRealFlightsAcrossSeamsAndBoundedLearnedRoutes() {
        var mains=List.of(main(-1,0,-1,32,1),main(0,0,1493,571,2),main(1,0,2860,83,3));
        var provider = new MainIslands(1494,1,(x,z) -> z==0 && Math.abs(x)<=1 ? mains.get(x+1) : null);
        var rotations=new HashSet<Integer>();
        var heights=new HashSet<Integer>();
        for (long seed : new long[]{0,3,19,56,80,42}) {
            var world = new Walk(new CourtNetwork(seed,POLICY,provider));
            var start=new At(mains.get(1).blockX(),16,mains.get(1).blockZ());
            var reached=world.distances(start);
            for (var a : mains) {
                var socket=world.district(a.blockX(),a.blockZ()).sockets().stream().filter(s->s.main().equals(a)).findFirst().orElseThrow();
                var node=new At(a.blockX(),16,a.blockZ());
                rotations.add(socket.turns()); heights.add(socket.height());
                assertEquals(EXIT,world.at(node.step(0,1,0)));
                assertTrue(reached.containsKey(node),node::toString);
                assertTrue(reached.get(node)<=2*Math.hypot(start.x-node.x,start.z-node.z)+64);
                int dx=0,dz=20+socket.radius();
                for (int i=0;i<socket.turns();i++) { int tmp=dx; dx=-dz; dz=tmp; }
                var court=node.step(dx,0,dz);
                assertTrue(reached.containsKey(court));
                assertEquals(SKY,world.at(court.step(0,socket.height()-2,0)));
                assertEquals(WALL,world.at(court.step(0,socket.height()-1,0)));
                for (int level : new int[]{6,12}) {
                    int x=0,z=level==6 ? -4 : 5;
                    for (int i=0;i<socket.turns();i++) { int tmp=x; x=-z; z=tmp; }
                    var bridge=court.step(x,level,z);
                    assertEquals(DECK,world.at(bridge));
                    assertTrue(reached.containsKey(bridge),bridge::toString);
                }
            }
            assertEquals(3,world.cache.values().stream().mapToInt(d->d.sockets().size()).sum());
            assertEquals(world.district(-1,0).structure().volumes(),world.network.plan(-1,0).structure().volumes());
        }
        assertEquals(4,rotations.size());
        assertEquals(Set.of(27,65,97,129),heights);
    }

    @Test void flybyUsesRoundedCornersHeightClippingAndDiscontinuity() {
        var island=new MainIslands.Main(new MainIslands.Key(1,-2,3),0,40,0,-10,20,-10,10,45,10);
        var detection=new VisitPolicy(true,64,64);
        var west=new VisitSweep.Position(-200,30,0);
        var east=new VisitSweep.Position(200,30,0);
        assertTrue(VisitSweep.sample(detection,west,east).touches(island));
        assertFalse(VisitSweep.sample(detection,null,east).touches(island));
        assertFalse(VisitSweep.sample(detection,new VisitSweep.Position(-400,30,0),east).touches(island));
        assertFalse(VisitSweep.sample(detection,null,new VisitSweep.Position(-65,30,-65)).touches(island));
        assertTrue(VisitSweep.sample(detection,null,new VisitSweep.Position(-55,30,-55)).touches(island));
        assertFalse(VisitSweep.sample(detection,null,new VisitSweep.Position(0,19.99,0)).touches(island));
        assertFalse(VisitSweep.sample(detection,west,new VisitSweep.Position(200,400,0)).touches(island));
        assertTrue(VisitSweep.sample(detection,null,new VisitSweep.Position(0,109,0)).touches(island));
    }

    private static final RoomPolicy ROOMS=new RoomPolicy(40,40,50,5,12,"kaleidoscope_cookery:stove","refurbished_furniture:oak_desk");
    private static final CourtPolicy FURNISHED=new CourtPolicy(2,20,20,10,POLICY.trim(),POLICY.deck(),
            POLICY.table(),POLICY.basin(),POLICY.sink(),POLICY.toilet(),Optional.of(ROOMS));

    private static CourtPolicy connected(int raised,int upper) {
        return new CourtPolicy(3,20,20,10,POLICY.trim(),POLICY.deck(),POLICY.table(),POLICY.basin(),
                POLICY.sink(),POLICY.toilet(),Optional.of(ROOMS),Optional.of(new RoutePolicy(32,raised,upper)));
    }

    @Test void savedRoutesAreExplicitAndDoNotRelabelFurnishedWorlds() {
        var v3=connected(70,50);
        var json=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,v3).getOrThrow();
        assertEquals(v3,CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow());
        var legacy=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,FURNISHED).getOrThrow();
        assertFalse(legacy.getAsJsonObject().has("routes"));
        assertNotEquals(GenerationFingerprint.of(42,legacy,"native"),GenerationFingerprint.of(42,json,"native"));
        for (var field:List.of("edge_spread","raised_percent","upper_crossing_percent")) {
            var bad=json.deepCopy().getAsJsonObject();
            bad.getAsJsonObject("routes").addProperty(field,101);
            assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,bad).isError());
        }
        json.getAsJsonObject().addProperty("version",2);
        assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).isError());
        legacy.getAsJsonObject().addProperty("version",3);
        assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,legacy).isError());
    }

    @Test void furnishedPolicyRoundtripsAndRequiresVersionTwo() {
        var json=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,FURNISHED).getOrThrow();
        assertEquals(FURNISHED,CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow());
        json.getAsJsonObject().addProperty("version",1);
        assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).isError());
        json.getAsJsonObject().remove("rooms");
        assertEquals(POLICY,CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow());
    }

    @Test void boundedProgramsCoverAllFamiliesAndKeepFittingsOnSupport() {
        var main=main(0,0,1024,1024,0);
        var provider=new MainIslands(2400,1,(x,z)->x==0 && z==0 ? main : null);
        var seen=EnumSet.noneOf(CourtRooms.Family.class);
        var roles=EnumSet.noneOf(PrisonSpatialPlan.Fixture.class);
        for (int seed=0;seed<80;seed++) {
            var plan=new CourtNetwork(seed,FURNISHED,provider).plan(0,0).structure();
            for (var family : CourtRooms.Family.values()) if (plan.volumes().stream().anyMatch(
                    v->v.id().startsWith("room/"+family.name().toLowerCase(Locale.ROOT)+"_"))) seen.add(family);
            assertTrue(plan.fittings().size()<=64);
            assertTrue(plan.fittings().values().stream().filter(f->f.fixture().cache()).count()<=16);
            plan.fittings().forEach((point,f)->{
                roles.add(f.fixture());
                assertTrue(plan.materialAt(point.x(),point.y()-1,point.z()).solid(),point::toString);
                assertEquals(FITTING,plan.materialAt(point.x(),point.y(),point.z()));
            });
        }
        assertEquals(EnumSet.allOf(CourtRooms.Family.class),seen);
        assertEquals(EnumSet.range(PrisonSpatialPlan.Fixture.TABLE,PrisonSpatialPlan.Fixture.SERVICE),roles);
    }

    private static At relative(CourtNetwork.Socket socket, int x, int floor, int z) {
        for (int i=0; i<socket.turns(); i++) {
            int next=-z;
            z=x;
            x=next;
        }
        return new At(socket.main().blockX()+x,16+floor,socket.main().blockZ()+z);
    }

    // Independent of the client observer. Its arranged views must be reachable
    // from the entry on foot even when a flight or door crosses a region seam.
    private static void checkReviewPositions(Walk walk, CourtNetwork.Socket socket, Map<At,Integer> reached) {
        checkReviewPositions(walk,socket,reached,false);
    }

    private static void checkReviewPositions(Walk walk, CourtNetwork.Socket socket, Map<At,Integer> reached,boolean wallTanks) {
        int r=socket.radius(), center=20+r;
        for (int[] local : new int[][]{
                {0,0,9}, {0,0,4}, {0,0,center-12}, {-5,0,center-9}, {5,0,center-9},
                {0,12,center+5}, {r-6,0,center-4}, {0,6,center-4}, {-r-13,6,center}, {-r-14,36,center-10},
                {-r-14,36,center+11}, {r+15,6,center-28}}) {
            var floor=relative(socket,local[0],local[1],local[2]);
            assertTrue(reached.containsKey(floor), () -> "No walk to "+floor+" at "+socket);
        }
        for (int y=1;y<6;y++) assertEquals(AIR,walk.at(relative(socket,r-6,y,center-4)));
        assertEquals(DETAIL,walk.at(relative(socket,r-6,6,center-4)));
        assertEquals(SKY,walk.at(relative(socket,r-6,socket.height()-2,center-4)));
        for (int[] sky : new int[][]{{-5,1,-9},{5,1,-9},{0,13,5}}) {
            for (int y=sky[1]; y<socket.height()-2; y++)
                assertEquals(AIR,walk.at(relative(socket,sky[0],y,center+sky[2])));
            assertEquals(SKY,walk.at(relative(socket,sky[0],socket.height()-2,center+sky[2])));
            assertEquals(WALL,walk.at(relative(socket,sky[0],socket.height()-1,center+sky[2])));
        }
        var witnesses = Map.of(
                relative(socket,-r-16,37,center+17),PrisonSpatialPlan.Fixture.SINK,
                relative(socket,-r-21,37,center+17),PrisonSpatialPlan.Fixture.STOVE,
                relative(socket,-r-17,37,center-6),PrisonSpatialPlan.Fixture.TABLE,
                relative(socket,r+15,7,center-31),PrisonSpatialPlan.Fixture.TOILET);
        witnesses.forEach((at,type)->{
            var district=walk.district(at.x,at.z);
            var point=new PrisonSpatialPlan.Point(at.x&255,at.y,at.z&255);
            assertEquals(type,district.structure().fittings().get(point).fixture());
        });
        checkRestroom(walk,socket,reached,wallTanks);
    }

    private static void checkRestroom(Walk walk,CourtNetwork.Socket socket,Map<At,Integer> reached) {
        checkRestroom(walk,socket,reached,false);
    }

    private static void checkRestroom(Walk walk,CourtNetwork.Socket socket,Map<At,Integer> reached,boolean wallTanks) {
        int door=socket.radius()+12, z=20+socket.radius()-28;
        for (int i=0;i<=7;i++) assertTrue(reached.containsKey(relative(socket,door+i,6,z)));
        for (int i:new int[]{3,7}) {
            for (int dz=1;dz<=2;dz++)
                assertTrue(reached.containsKey(relative(socket,door+i,6,z-dz)));
            var at=relative(socket,door+i,7,z-3);
            var point=new PrisonSpatialPlan.Point(at.x&255,at.y,at.z&255);
            var fitting=walk.district(at.x,at.z).structure().fittings().get(point);
            assertEquals(PrisonSpatialPlan.Fixture.TOILET,fitting.fixture());
            assertEquals(((wallTanks ? 0 : 2)+socket.turns())&3,fitting.facing());
        }
        for (int i:new int[]{2,6,9}) for (int rise=1;rise<=3;rise++) for (int dz=1;dz<=3;dz++)
            assertEquals(QUARTZ,walk.at(relative(socket,door+i,6+rise,z-dz)));
        for (int i=3;i<=8;i++) assertEquals(i==4 || i==6 ? TROUGH : QUARTZ,
                walk.at(relative(socket,door+i,7,z+3)));
    }

    @Test void reachEveryDoorAndBothTiersFromTheExit() {
        var main=main(0,0,1024,1024,0);
        var provider=new MainIslands(2400,1,(x,z)->x==0 && z==0 ? main : null);
        for (int seed=0;seed<8;seed++) {
            var walk=new Walk(new CourtNetwork(seed,FURNISHED,provider));
            var plan=walk.district(128,128).structure();
            var distances=walk.distances(new At(128,16,128));
            checkReviewPositions(walk,walk.district(128,128).sockets().getFirst(),distances);
            int doors=0;
            for (var volume:plan.volumes()) {
                for (var family:CourtRooms.Family.values()) {
                    if (!volume.id().startsWith("room/"+family.name().toLowerCase(Locale.ROOT)+"_")) continue;
                    doors++;
                    var b=volume.box();
                    boolean connected=false;
                    for (int x=b.minX()+1;x<b.maxX()-1;x++) for (int z=b.minZ()+1;z<b.maxZ()-1;z++)
                        if (distances.containsKey(new At(x,b.minY(),z))) connected=true;
                    assertTrue(connected,seed+" cannot enter "+volume);
                }
            }
            assertEquals(17,doors);
            assertTrue(distances.keySet().stream().anyMatch(at->at.y==82));
        }
    }

    @Test void threeFurnishedAnchorsCoverAllRoomsAcrossSignedSeams() {
        // Frozen provider seeds exercise the ordinary selection path, including execution.
        int[] selected={0,1,176};
        var mains=List.of(main(-1,0,-1,32,selected[0]),main(0,0,1493,571,selected[1]),main(1,0,2860,83,selected[2]));
        var provider=new MainIslands(1494,1,(x,z)->z==0 && Math.abs(x)<=1 ? mains.get(x+1) : null);
        var network=new CourtNetwork(0,FURNISHED,provider);
        var walk=new Walk(network);
        var distances=walk.distances(new At(-1,16,4));
        for (var a:mains) {
            assertTrue(distances.containsKey(new At(a.blockX(),16,a.blockZ())));
            var socket=walk.district(a.blockX(),a.blockZ()).sockets().stream()
                    .filter(s->s.main().equals(a)).findFirst().orElseThrow();
            checkReviewPositions(walk,socket,distances);
        }
        var seen=EnumSet.noneOf(CourtRooms.Family.class);
        int exits=0,panels=0,fits=0;
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=0;dz++) {
            var plan=walk.district(dx*256,dz*256).structure();
            var replay=network.plan(dx,dz).structure();
            assertEquals(plan.volumes(),replay.volumes());
            assertEquals(plan.fittings(),replay.fittings());
            for (var v:plan.volumes()) {
                if (v.material()==EXIT) exits++;
                if (v.material()==PANEL) panels+=v.box().maxY()-v.box().minY();
                if (!v.id().startsWith("room/")) continue;
                for (var f:CourtRooms.Family.values()) if (v.id().startsWith("room/"+f.name().toLowerCase(Locale.ROOT)+"_"))
                    seen.add(f);
            }
            var emitted=new HashSet<PrisonSpatialPlan.Point>();
            for(int i=15;i>=0;i--) for(int j=0;j<16;j++) plan.emitChunk(i,j,(x,z,from,to,material)->{
                if(material==FITTING) {
                    assertEquals(1,to-from);
                    assertTrue(emitted.add(new PrisonSpatialPlan.Point(x,from,z)));
                }
            });
            assertEquals(plan.fittings().keySet(),emitted);
            fits+=emitted.size();
        }
        assertEquals(3,exits); assertEquals(6,panels);
        assertEquals(EnumSet.allOf(CourtRooms.Family.class),seen);
        System.out.println("Three-anchor fixture seeds "+Arrays.toString(selected)+", fittings "+fits);
    }

    @Test void connectedWingsReachServiceAndInspectionLandingsAcrossSeams() {
        var mains=List.of(main(-1,0,-1,32,0),main(0,0,1493,571,1),main(1,0,2860,83,176));
        var source=new MainIslands(1494,1,(x,z)->z==0 && Math.abs(x)<=1 ? mains.get(x+1) : null);
        var walk=new Walk(new CourtNetwork(0,connected(70,100),source));
        var reached=walk.distances(new At(-1,16,4));
        for (var a:mains) {
            var socket=walk.district(a.blockX(),a.blockZ()).sockets().stream()
                    .filter(s->s.main().equals(a)).findFirst().orElseThrow();
            checkReviewPositions(walk,socket,reached);
            int r=socket.radius(), center=20+r;
            for (int side:new int[]{-1,1}) {
                for (int y:new int[]{36,66}) for (int i=0;i<=6;i++) {
                    var at=relative(socket,side*(r+30+i),y+i,center-49);
                    assertTrue(reached.containsKey(at),()->"Service stair "+at+" at "+socket);
                }
                for (int y:new int[]{6,36,66}) {
                    var at=relative(socket,side*(r+10),y,center+(y==6 ? 24 : -49));
                    assertTrue(reached.containsKey(at),at::toString);
                }
            }
            for (int y:new int[]{36,66}) {
                var at=relative(socket,0,y,center-46);
                assertTrue(reached.containsKey(at),at::toString);
            }
            for (var at:List.of(relative(socket,-r-16,12,center-43),relative(socket,r+22,42,center-34),
                    relative(socket,-r-14,6,center-37),relative(socket,r+48,42,center-9))) {
                assertTrue(reached.containsKey(at),()->"Unreachable room port "+at+" at "+socket);
            }
            assertEquals(PANEL,walk.at(relative(socket,r+27,37,center-35)));
            assertEquals(PANEL,walk.at(relative(socket,r+27,38,center-35)));
            assertFalse(reached.containsKey(relative(socket,r+28,36,center-35)),"Secret bypassed");
        }
        var seen=EnumSet.noneOf(CourtRooms.Family.class);
        for (int rx=-1;rx<=1;rx++) for (int rz=-1;rz<=0;rz++) {
            var plan=walk.district(rx*256,rz*256).structure();
            assertEquals(plan.volumes(),walk.network.plan(rx,rz).structure().volumes());
            for (var volume:plan.volumes()) if (volume.id().startsWith("room/"))
                for (var family:CourtRooms.Family.values())
                    if (volume.id().startsWith("room/"+family.name().toLowerCase(Locale.ROOT)+"_")) seen.add(family);
        }
        assertEquals(EnumSet.allOf(CourtRooms.Family.class),seen);
    }

    // Trace the observer's actual center lines without allowing a detour
    // through a nearby connected room to conceal a blocked door or a bad step.
    private static void line(Walk world, At start, At end) {
        line(world,start,end,false);
    }

    private static void line(Walk world, At start, At end,boolean avoidExit) {
        line(world,start,end,avoidExit,at->{});
    }

    private static void line(Walk world,At start,At end,boolean avoidExit,java.util.function.Consumer<At> check) {
        assertTrue(world.clear(start),start::toString);
        var at=start;
        int dx=Integer.signum(end.x-start.x), dz=Integer.signum(end.z-start.z);
        int dir=dx==1?1 : dx==-1?3 : dz==1?2:0;
        assertEquals(1,Math.abs(dx)+Math.abs(dz));
        while (at.x!=end.x || at.z!=end.z) {
            check.accept(at);
            var next=at.step(dx,0,dz);
            if (!world.clear(next)) {
                if (world.at(next.step(0,1,0))==STAIR_NORTH.rotated(dir)) next=next.step(0,1,0);
                else if (world.at(at)==STAIR_SOUTH.rotated(dir)) next=next.step(0,-1,0);
                assertTrue(world.clear(next),"Blocked from "+at+" toward "+end+" at "+next);
            }
            if (avoidExit) assertNotEquals(EXIT,world.at(next.step(0,1,0)),next.toString());
            at=next;
        }
        assertEquals(end,at);
    }

    private static void trace(Walk world, CourtNetwork.Socket socket, int side,int[][] path) {
        At previous=null;
        for (var local:path) {
            var next=relative(socket,side*(socket.radius()+local[0]),local[1],20+socket.radius()+local[2]);
            if (previous!=null) {
                line(world,previous,next);
                line(world,next,previous);
            }
            previous=next;
        }
    }

    @Test void maintenanceActionsHaveStandingRoomAndExactlyOneTwoBlockOpening() {
        var main=main(-1,0,-1,32,0);
        var provider=new MainIslands(2400,1,(x,z)->x==-1 && z==0 ? main : null);
        var turns=new HashSet<Integer>();
        for(int seed=0;seed<48;seed++) {
            var world=new Walk(new CourtNetwork(seed,connected(70,50),provider));
            var socket=world.district(-1,4).sockets().getFirst();
            turns.add(socket.turns());
            int x=socket.radius()+12,z=20+socket.radius()-35;
            for (var place:new int[][]{{5,-4},{9,-2},{12,2},{13,0},{14,1},{16,0},{17,0}}) {
                var floor=relative(socket,x+place[0],36,z+place[1]);
                assertTrue(world.clear(floor),floor::toString);
            }
            for (int offset=-6;offset<=6;offset++) {
                var p=relative(socket,x+15,37,z+offset);
                for (int h=0;h<2;h++) assertEquals(offset==0 ? PANEL : WALL,world.at(p.step(0,h,0)));
                assertTrue(world.at(p.step(0,-1,0)).solid());
                assertEquals(WALL,world.at(p.step(0,2,0)));
            }
            var expected=Map.of(relative(socket,x+5,37,z-6),PrisonSpatialPlan.Fixture.CRAFT,
                    relative(socket,x+18,37,z),PrisonSpatialPlan.Fixture.SERVICE);
            expected.forEach((point,kind)->{
                assertEquals(FITTING,world.at(point));
                var plan=world.district(point.x,point.z).structure();
                var key=new PrisonSpatialPlan.Point(point.x&255,point.y,point.z&255);
                assertEquals(kind,plan.fittings().get(key).fixture());
            });
        }
        assertEquals(Set.of(0,1,2,3),turns);
    }

    @Test void everyGalleryHasAnUnbrokenPathFromItsRoomToTheRearSpine() {
        var a=main(0,0,1024,1024,0);
        var source=new MainIslands(2400,1,(x,z)->x==0 && z==0 ? a : null);
        var galleries=EnumSet.of(CourtRooms.Family.ADMIN,CourtRooms.Family.MESS,CourtRooms.Family.LAUNDRY,
                CourtRooms.Family.INTAKE,CourtRooms.Family.INFIRMARY,CourtRooms.Family.VISITATION,
                CourtRooms.Family.FORGE,CourtRooms.Family.CLOTH,CourtRooms.Family.WORKSHOP,CourtRooms.Family.ARCHIVE,
                CourtRooms.Family.LIBRARY,CourtRooms.Family.CHAPEL,CourtRooms.Family.EXECUTION);
        var observed=EnumSet.noneOf(CourtRooms.Family.class);
        var turns=new HashSet<Integer>();
        for (int seed=0;seed<80;seed++) {
            var world=new Walk(new CourtNetwork(seed,connected(70,50),source));
            var district=world.district(128,128);
            var socket=district.sockets().getFirst();
            turns.add(socket.turns());
            assertTrue(district.structure().volumes().size()<=4096);
            district.structure().fittings().forEach((point,fit)->{
                var at=new At(point.x(),point.y(),point.z());
                assertEquals(FITTING,world.at(at));
                assertTrue(world.at(at.step(0,-1,0)).solid(),at::toString);
            });
            // Kitchen has a ground service entrance and a sill at the mess,
            // not an interior balcony in its nine-block shell.
            trace(world,socket,-1,new int[][]{{10,36,11},{29,36,11}});
            assertEquals(QUARTZ,world.at(relative(socket,-socket.radius()-20,37,23+socket.radius())));
            trace(world,socket,-1,new int[][]{{14,6,-43},{14,6,-31},{36,6,-31},{36,6,-43},{16,12,-43}});
            trace(world,socket,1,new int[][]{{48,42,-25},{22,42,-25},{22,42,-35}});
            line(world,relative(socket,-socket.radius()-10,36,socket.radius()-26),
                    relative(socket,socket.radius()+10,36,socket.radius()-26));
            for (var room:CourtRooms.program(ROOMS,new SplittableRandom(seed^0x47b3d10d7630ee4aL))) {
                var family=room.family();
                int y=room.floor(), door=room.center();
                if (door==0 && !galleries.contains(family)) {
                    int lane=family==CourtRooms.Family.RADIAL ? -4 : -2;
                    int turn=12+family.depth-4;
                    trace(world,socket,room.side(),new int[][]{{10,y,0},{13,y,0},{13,y,lane},
                            {turn,y,lane},{turn,y,24},{10,y,24},{10,y,0}});
                }
                if (!galleries.contains(family)) continue;
                int deck=door+family.width/2-2;
                observed.add(family);
                trace(world,socket,room.side(),new int[][]{{10,y,-46},{10,y,-49},{48,y+6,-49},
                        {48,y+6,deck},{14,y,deck}});
                if (family==CourtRooms.Family.ADMIN || family==CourtRooms.Family.MESS
                        || family==CourtRooms.Family.LAUNDRY)
                    trace(world,socket,room.side(),new int[][]{{14,y,deck},{14,y,door},{10,y,door},{10,y,-46}});
            }
        }
        assertEquals(13,galleries.size());
        assertEquals(galleries,observed);
        assertEquals(Set.of(0,1,2,3),turns);
    }

    private static final Set<CourtRooms.Family> HIGH=Set.of(CourtRooms.Family.MESS,CourtRooms.Family.LIBRARY,
            CourtRooms.Family.ARCHIVE,CourtRooms.Family.FORGE,CourtRooms.Family.CHAPEL);

    private static CourtPolicy highGalleries() {
        var policy=connected(70,50);
        var finishes=new CourtPolicy.Galleries("create:cut_andesite_bricks","create:industrial_iron_block","minecraft:oak_slab");
        var high=new CourtPolicy(4,20,20,10,policy.trim(),policy.deck(),policy.table(),policy.basin(),policy.sink(),
                policy.toilet(),policy.rooms(),policy.routes(),Optional.of(finishes));
        var json=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,high).getOrThrow();
        assertEquals(high,CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow());
        return high;
    }

    @Test void highGalleryConstructionKeepsTheExistingRoomProgramAndFittings() {
        var policy=highGalleries();
        var json=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,policy).getOrThrow().getAsJsonObject();
        var old=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,connected(70,50)).getOrThrow();
        assertNotEquals(GenerationFingerprint.of(42,old,"native"),GenerationFingerprint.of(42,json,"native"));
        var missing=json.deepCopy();
        missing.remove("routes");
        assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,missing).isError());
        missing=json.deepCopy();
        missing.remove("galleries");
        assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,missing).isError());
        var stale=json.deepCopy();
        stale.addProperty("version",3);
        assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,stale).isError());
        for (var key:List.of("iron","bench","masonry")) {
            var wrong=json.deepCopy();
            wrong.getAsJsonObject("galleries").addProperty(key,"minecraft:tnt");
            assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,wrong).isError());
        }
        json.addProperty("version",5);
        assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).isError());
        var main=main(0,0,1024,1024,0);
        var source=new MainIslands(2400,1,(x,z)->x==0 && z==0 ? main : null);
        for (int seed=0;seed<12;seed++) {
            var previous=new CourtNetwork(seed,connected(70,50),source).plan(0,0);
            var current=new CourtNetwork(seed,policy,source).plan(0,0);
            assertEquals(previous.sockets(),current.sockets());
            assertEquals(previous.structure().fittings(),current.structure().fittings());
            var s=current.sockets().getFirst();
            var mess=relative(s,-s.radius()-16,48,s.radius());
            assertEquals(AIR,previous.structure().materialAt(mess.x,mess.y,mess.z));
            assertEquals(DECK,current.structure().materialAt(mess.x,mess.y,mess.z));
        }
    }

    private static At inside(CourtNetwork.Socket socket,CourtRooms.Room room,int x,int y,int z) {
        return relative(socket,room.side()*(socket.radius()+socket.doorDepth()+x),room.floor()+y,20+socket.radius()+room.center()+z);
    }

    private static void transverseFlight(Walk walk,CourtNetwork.Socket s,CourtRooms.Room room,int x,int base,int sign) {
        int lane=room.family().width/2-2;
        for (int offset=-1;offset<=1;offset++) {
            var from=inside(s,room,x+offset,base,-sign*lane);
            var to=inside(s,room,x+offset,base+6,sign*lane);
            line(walk,from,to);
            line(walk,to,from);
            for (int i=0;i<6;i++) {
                int z=sign*(i+2-lane);
                var step=inside(s,room,x+offset,base+i+1,z);
                assertEquals((sign==1 ? STAIR_SOUTH : STAIR_NORTH).rotated(s.turns()),walk.at(step));
                for (int edge:new int[]{-2,2}) for (int h=1;h<=2;h++)
                    assertEquals(TRIM,walk.at(inside(s,room,x+edge,base+i+1+h,z)));
            }
        }
    }

    @Test void tallRoomsHaveGuardedWalkableLevelsAndFurnishedBays() {
        var a=main(0,0,1024,1024,0);
        var source=new MainIslands(2400,1,(x,z)->x==0 && z==0 ? a : null);
        var observed=EnumSet.noneOf(CourtRooms.Family.class);
        var turns=new HashSet<Integer>();
        var policy=highGalleries();
        for (int seed=0;seed<80;seed++) {
            var walk=new Walk(new CourtNetwork(seed,policy,source));
            var district=walk.district(128,128);
            var s=district.sockets().getFirst();
            turns.add(s.turns());
            assertTrue(district.structure().volumes().size()<=4096);
            for (var room:CourtRooms.program(ROOMS,new SplittableRandom(seed^0x47b3d10d7630ee4aL))) {
                var family=room.family();
                if (!HIGH.contains(family)) continue;
                observed.add(family);
                int lane=family.width/2-2, rear=family.depth-7;
                transverseFlight(walk,s,room,rear,6,-1);
                for (int i=-1;i<=1;i++) {
                    var ground=inside(s,room,2,0,lane+i);
                    var exit=inside(s,room,family.depth,6,lane+i);
                    line(walk,ground,exit);
                    line(walk,exit,ground);
                    var front=inside(s,room,3,12,-lane+i);
                    var back=inside(s,room,rear,12,-lane+i);
                    line(walk,front,back);
                    line(walk,back,front);
                }
                assertEquals(DECK,walk.at(inside(s,room,9,12,3-lane)));
                assertTrue(walk.clear(inside(s,room,9,12,3-lane)));
                assertEquals(TRIM,walk.at(inside(s,room,9,13,5-lane)));
                assertEquals(GLASS,walk.at(inside(s,room,9,14,5-lane)));
                if (family==CourtRooms.Family.LIBRARY || family==CourtRooms.Family.ARCHIVE)
                    assertEquals(BOOKS,walk.at(inside(s,room,8,15,3-lane)));
                if (family==CourtRooms.Family.CHAPEL) {
                    transverseFlight(walk,s,room,4,12,1);
                    var front=inside(s,room,4,18,lane);
                    var back=inside(s,room,rear,18,lane);
                    line(walk,front,back);
                    line(walk,back,front);
                }
            }
        }
        assertEquals(Set.of(0,1,2,3),turns);
        assertEquals(HIGH,observed);
    }

    private static CourtPolicy housing() {
        var json=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,highGalleries()).getOrThrow().getAsJsonObject();
        var old=GenerationFingerprint.of(42,json,"native");
        json.addProperty("cell_masonry","create:small_andesite_bricks");
        assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).isError());
        json.addProperty("version",5);
        var next=CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();
        assertEquals(json,CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,next).getOrThrow());
        assertNotEquals(old,GenerationFingerprint.of(42,json,"native"));
        json.addProperty("cell_masonry","minecraft:stone");
        assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).isError());
        return next;
    }

    private long onlyWing(CourtRooms.Family target) {
        for (long key=0;key<512;key++) {
            var rooms=CourtRooms.program(ROOMS,new SplittableRandom((42L^key)^0x47b3d10d7630ee4aL));
            var selected=rooms.stream().map(CourtRooms.Room::family).filter(f->
                    f==CourtRooms.Family.GALLERY || f==CourtRooms.Family.RADIAL).toList();
            if (selected.equals(List.of(target))) return key;
        }
        throw new AssertionError("Missing test seed");
    }

    @Test void sparseHousingSurveyFindsRealDoorBeyondFirstTwentyFiveDistricts() {
        var near=main(-1,-1,-1,-1,onlyWing(CourtRooms.Family.GALLERY));
        var far=main(2,-1,4097,-1,onlyWing(CourtRooms.Family.RADIAL));
        var source=new MainIslands(2048,1,(cx,cz)->cz!=-1 ? null : cx==-1 ? near : cx==2 ? far : null);
        var network=new CourtNetwork(42,housing(),source);
        var calls=new HashSet<MainIslands.Key>();
        var measured=new MainIslands(2048,1,(cx,cz)->{
            assertTrue(calls.add(new MainIslands.Key(cx,cz,0)),"duplicate provider read");
            return source.source().accepted(cx,cz);
        });
        var plans=new AtomicInteger();
        var survey=HousingSurvey.find(measured,42,ROOMS,-1,-1,(x,z)->{
            plans.incrementAndGet();
            return network.plan(x,z);
        });
        assertEquals(3,survey.ring());
        assertEquals(calls.size(),survey.cells());
        assertEquals(2,survey.anchors());
        assertEquals(4,plans.get()); // only selected owners and clipped doors
        assertEquals(List.of("gallery","radial"),survey.wings().stream().map(HousingSurvey.Wing::family).toList());
        assertEquals(List.of(near,far),survey.wings().stream().map(w->w.socket().main()).toList());
        assertEquals(survey,HousingSurvey.find(source,42,ROOMS,-1,-1,network::plan));
        for (var wing:survey.wings()) {
            var point=wing.point(0,0,0);
            var body=network.plan(point.x()>>8,point.z()>>8).structure();
            assertEquals(AIR,body.materialAt(point.x()&255,point.y(),point.z()&255));
            assertNotEquals(AIR,body.materialAt(point.x()&255,point.y()-1,point.z()&255));
        }
        var empty=network.plan(6,6);
        var reads=new AtomicInteger();
        assertThrows(IllegalStateException.class,()->HousingSurvey.find(source,42,ROOMS,-1,-1,
                (x,z)->reads.incrementAndGet()==2 ? empty : network.plan(x,z)));
        System.out.println("Housing survey found both at ring "+survey.ring()+" after "+survey.cells()
                +" distinct cells and "+plans.get()+" district lookups");
    }

    @Test void missingHousingAndHaloOnlyAnchorsNeverManufactureDoors() {
        for (int spacing:new int[]{720,1494,2048,3200}) {
            var calls=new AtomicInteger();
            var source=new MainIslands(spacing,2,(x,z)->{
                calls.incrementAndGet();
                // A valid provider can return an anchor just over a query boundary.
                return x==0 && z==0 ? main(0,0,0,0,onlyWing(CourtRooms.Family.RADIAL)) : null;
            });
            var result=HousingSurvey.find(source,42,ROOMS,-9,-9,(x,z)->fail("Unexpected district"));
            assertEquals(calls.get(),result.cells());
            assertTrue(result.cells()>0 && result.cells()<=1024);
            assertTrue(result.wings().isEmpty());
            assertEquals(0,result.anchors());
            assertTrue(result.ring()<=8);
        }
    }

    private static At standingFloor(PrisonSpatialPlan.Point p) {
        return new At(p.x(),p.y()-1,p.z());
    }

    private static void checkProgress(Walk walk,List<PrisonSpatialPlan.Point> path) {
        for (int i=1;i<path.size();i++) {
            int move=i;
            line(walk,standingFloor(path.get(i-1)),standingFloor(path.get(i)),true,at->{
                assertEquals(move,RoomDirectory.nextMove(path,at.x,at.y+1,at.z),at::toString);
                boolean stairs=switch (walk.at(at)) {
                    case STAIR_NORTH, STAIR_SOUTH, STAIR_EAST, STAIR_WEST -> true;
                    default -> false;
                };
                assertEquals(stairs ? move : 0,RoomDirectory.nextMove(path,at.x,at.y+0.5,at.z),at::toString);
                assertEquals(0,RoomDirectory.nextMove(path,at.x,at.y+1.5,at.z),at::toString);
            });
        }
        var last=path.getLast();
        assertEquals(path.size(),RoomDirectory.nextMove(path,last.x(),last.y(),last.z()));
    }

    private static void verifyDirectory(Walk walk,CourtNetwork.Socket socket,long seed) {
        var doors=new HashSet<At>();
        var names=new HashSet<String>();
        for (var level:RoomDirectory.Level.legacy()) {
            var page=RoomDirectory.doors(socket,seed,ROOMS,level);
            assertEquals(level==RoomDirectory.Level.UPPER ? 5 : 6,page.size());
            assertEquals(1,page.getFirst().side());
            assertEquals(-1,page.getLast().side());
            for (var door:page) {
                var pos=door.entrance();
                assertEquals(17+level.floor,pos.y());
                assertTrue(names.add(door.name()));
                assertTrue(doors.add(standingFloor(pos)));
                var plan=walk.district(pos.x(),pos.z()).structure();
                var shells=plan.volumes().stream().filter(v->v.id().startsWith("room/")
                        && v.box().contains(pos.x()&255,pos.y(),pos.z()&255)).toList();
                assertEquals(1,shells.size());
                assertTrue(shells.getFirst().id().startsWith("room/"+door.family()+"_"));
                assertEquals(relative(socket,door.side()*(socket.radius()-4),0,8+socket.radius()),
                        standingFloor(door.firstStair()));
                checkProgress(walk,door.route());
                checkProgress(walk,door.route().reversed());
            }
        }
        assertEquals(17,doors.size());
    }

    private static void housingWalk(Walk walk,CourtNetwork.Socket s,CourtRooms.Room room,int[][] path) {
        At previous=null;
        for (var row:path) {
            var here=inside(s,room,row[0],row[1],row[2]);
            if (previous!=null) {
                line(walk,previous,here);
                line(walk,here,previous);
            }
            previous=here;
        }
    }

    @Test void housingLoopsClimbInBothDirectionsWithoutChangingCohortOrRewards() {
        var a=main(0,0,1024,1024,0);
        var source=new MainIslands(2400,1,(x,z)->x==0 && z==0 ? a : null);
        var turns=new HashSet<Integer>();
        var radial=new HashSet<Integer>();
        var policy=housing();
        var prior=highGalleries();
        int largest=0;
        for (int seed=0;seed<96;seed++) {
            var walk=new Walk(new CourtNetwork(seed,policy,source));
            var district=walk.district(128,128);
            var s=district.sockets().getFirst();
            if (!turns.contains(s.turns())) verifyDirectory(walk,s,seed);
            var old=new CourtNetwork(seed,prior,source).plan(0,0);
            assertEquals(old.sockets(),district.sockets());
            assertEquals(old.structure().fittings(),district.structure().fittings());
            var doors=HousingSurvey.local(s,seed,ROOMS);
            assertTrue(doors.size()==2 || doors.size()==3);
            assertEquals(doors.size(),doors.stream().map(HousingSurvey.Wing::family).distinct().count());
            for (var wing:doors) {
                var door=wing.point(0,0,0);
                assertTrue(walk.clear(standingFloor(door)));
                assertEquals(1,district.structure().volumes().stream().filter(v->
                        v.id().startsWith("room/"+wing.family()+"_")
                                && v.box().contains(door.x(),door.y(),door.z())).count());
                assertEquals(standingFloor(door),standingFloor(wing.approach().getLast()));
            }
            largest=Math.max(largest,district.structure().volumes().size());
            assertTrue(largest<=4096);
            for (var room:CourtRooms.program(ROOMS,new SplittableRandom(seed^0x47b3d10d7630ee4aL))) {
                if (room.family()==CourtRooms.Family.GALLERY || room.family()==CourtRooms.Family.RADIAL) {
                    var wing=new HousingSurvey.Wing(room.family().name().toLowerCase(Locale.ROOT),s,room.side(),room.floor());
                    var front=wing.approach();
                    assertEquals(relative(s,0,0,4),standingFloor(front.getFirst()));
                    assertEquals(inside(s,room,0,0,0),standingFloor(front.getLast()));
                    for (var route:List.of(front,wing.rearLoop())) for (int i=1;i<route.size();i++) {
                        var from=standingFloor(route.get(i-1));
                        var to=standingFloor(route.get(i));
                        line(walk,from,to);
                        line(walk,to,from);
                    }
                }
                switch(room.family()) {
                    case GALLERY -> {
                        turns.add(s.turns());
                        housingWalk(walk,s,room,new int[][]{{0,0,0},{2,0,0},{2,0,6},{35,6,6},{35,12,-6},
                                {23,12,-6},{23,12,6},{12,12,6},{12,6,-6},{2,0,-6},{2,0,0}});
                        for (int offset=-1;offset<=1;offset++) {
                            for (int[] leg:new int[][]{{35,6,6,-6,12},{12,-6,6,6,12},{23,-6,6,6,6},{23,-6,12,6,12}})
                                housingWalk(walk,s,room,new int[][]{{leg[0]+offset,leg[2],leg[1]},
                                        {leg[0]+offset,leg[4],leg[3]}});
                            for (int z:new int[]{6+offset,-6+offset})
                                housingWalk(walk,s,room,new int[][]{{2,0,z},{35,6,z}});
                        }
                        for (int y:new int[]{0,6,12}) for (int side:new int[]{-1,1})
                            for (int x=12;x<=30;x+=6) {
                                housingWalk(walk,s,room,new int[][]{{x,y,6*side},{x,y,14*side}});
                                assertEquals(WOOL,walk.at(inside(s,room,x-2,y+1,14*side)));
                                assertEquals(CELL_BRICK,walk.at(inside(s,room,x+1,y+4,8*side)));
                                assertEquals(IRON,walk.at(inside(s,room,x,y+4,8*side)));
                            }
                        assertEquals(AIR,walk.at(inside(s,room,17,6,0)));
                        assertEquals(AIR,walk.at(inside(s,room,17,12,0)));
                        var bridge=inside(s,room,23,12,0);
                        assertEquals(AIR,old.structure().materialAt(bridge.x,bridge.y,bridge.z));
                        for (int side:new int[]{-1,1}) {
                            for (int i=1;i<=6;i++)
                                assertEquals(GLASS,walk.at(inside(s,room,i+2,i+2,8*side)));
                            for (int y:new int[]{6,12}) for (int x=34;x<=39;x++)
                                assertEquals(GLASS,walk.at(inside(s,room,x,y+2,8*side)));
                        }
                    }
                    case RADIAL -> {
                        radial.add(s.turns());
                        housingWalk(walk,s,room,new int[][]{{0,0,0},{2,0,0},{2,0,6},{20,6,6},
                                {20,6,-6},{2,0,-6},{2,0,0}});
                        housingWalk(walk,s,room,new int[][]{{2,0,0},{20,0,0}});
                        assertEquals(GLASS,walk.at(inside(s,room,20,3,-3)));
                        assertEquals(CELL_BRICK,walk.at(inside(s,room,17,2,-3)));
                    }
                    case ISOLATION -> {
                        assertEquals(GLASS,walk.at(inside(s,room,6,2,0)));
                        housingWalk(walk,s,room,new int[][]{{5,0,-2},{5,0,6}});
                    }
                    case DORM -> {
                        assertEquals(BENCH,walk.at(inside(s,room,6,1,-9)));
                        housingWalk(walk,s,room,new int[][]{{2,0,-8},{26,0,-8}});
                    }
                    default -> {}
                }
            }
        }
        assertEquals(Set.of(0,1,2,3),turns);
        assertEquals(turns,radial);
        System.out.println("Construction 5 housing, 96 seeds, 4 rotations, largest plan "+largest);
    }

    @Test void threeConnectedAnchorsServeBothSidesOfEachCounterAndEveryUpperBay() {
        threeAnchors(highGalleries());
    }

    @Test void threeAnchorsIncludeAllHousingTiersAcrossSignedSeams() {
        threeAnchors(housing());
    }

    private static CourtPolicy towers() {
        var json=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,housing()).getOrThrow().getAsJsonObject();
        var old=GenerationFingerprint.of(42,json,"native");
        var levels=JsonParser.parseString("{\"middle_percent\":45,\"upper_percent\":35}").getAsJsonObject();
        json.add("node_levels",levels);
        assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).isError());
        json.addProperty("version",6);
        var policy=CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();
        assertNotEquals(old,GenerationFingerprint.of(42,json,"native"));
        assertEquals(json,CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,policy).getOrThrow());
        for (int bad:new int[]{-1,0,55,100}) {
            levels.addProperty("upper_percent",bad);
            assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).isError());
        }
        json.remove("node_levels");
        assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).isError());
        return policy;
    }

    @Test void returnLandingsRetainTheFurnishedNetwork() { threeAnchors(towers()); }

    private static Walk upperReviewCourt() {
        var main=new MainIslands.Main(new MainIslands.Key(0,2,1795058285171725702L),
                1709,478,5813,821,58,4989,2597,898,6637);
        var provider=new MainIslands(2400,1,(x,z)->x==0 && z==2 ? main : null);
        return new Walk(new CourtNetwork(42,paired(65),provider));
    }

    @Test void actualUpperDirectoryJoinsBothStallsAcrossTheDistrictEdge() {
        var walk=upperReviewCourt();
        var socket=walk.district(213,726).sockets().getFirst();
        assertEquals(24,socket.radius());
        assertEquals(0,socket.turns());
        var door=RoomDirectory.doors(socket,42,ROOMS,RoomDirectory.Level.LOWER).get(1);
        assertEquals("restroom",door.family());
        assertEquals(new PrisonSpatialPlan.Point(249,23,742),door.entrance());
        var points=new ArrayList<>(RoomDirectory.entryToHall(socket));
        assertEquals(points.getLast(),door.route().getFirst());
        points.addAll(door.route().subList(1,door.route().size()));
        var path=new ArrayList<At>();
        for (var point:points) path.add(new At(point.x(),point.y()-1,point.z()));
        path.add(new At(252,22,742));
        path.add(new At(252,22,740));
        assertEquals(42,2*(path.size()-1));
        for (int i=1;i<path.size();i++) {
            line(walk,path.get(i-1),path.get(i),true);
            line(walk,path.get(i),path.get(i-1),true);
        }

        var reached=walk.distances(path.getFirst(),200,260,700,770);
        checkRestroom(walk,socket,reached);
        assertNotSame(walk.district(252,739),walk.district(256,739));
        line(walk,new At(252,22,742),new At(256,22,742),true);
        line(walk,new At(256,22,742),new At(256,22,740),true);
        for (int x:new int[]{252,256}) {
            assertEquals(AIR,walk.at(new At(x,24,739)));
            assertTrue(reached.containsKey(new At(x,22,740)));
        }
    }

    @Test void chalkInputAtTheSelectedUpperLandingUsesTheGeneratedPierAndFloor() {
        var walk=upperReviewCourt();
        var socket=walk.district(213,726).sockets().getFirst();
        assertTrue(socket.matches(213,97,726));
        assertEquals(215,socket.approachX());
        var mark=new At(215,97-32,728);
        assertEquals(AIR,walk.at(mark));
        assertEquals(MASONRY,walk.at(mark.step(0,-1,0)));
        assertEquals(QUARTZ,walk.at(mark.step(0,0,1)));
        for (int z=726;z<=728;z++)
            for (int y=97;y<=98;y++) assertEquals(AIR,walk.at(new At(215,y-32,z)));
    }

    @Test void exactArrivalsJoinTheDoorRoutesWithoutTouchingTheExit() {
        for (var policy:List.of(housing(),towers(),paired(65))) for (int x:new int[]{-1,-32}) {
            var a=main(-1,-1,x,-1,125);
            var provider=new MainIslands(1494,1,(cx,cz)->cx==-1 && cz==-1 ? a : null);
            int cases=policy.version()==5 ? 4 : 12;
            var seen=new HashSet<String>();
            for (int seed=0;seed<128 && seen.size()<cases;seed++) {
                var walk=new Walk(new CourtNetwork(seed,policy,provider));
                var s=walk.district(a.blockX(),a.blockZ()).sockets().getFirst();
                if (!seen.add(s.turns()+"/"+s.rise())) continue;
                var points=RoomDirectory.entryToHall(s);
                assertEquals(new HousingSurvey.Wing("gallery",s,1,66).approach().getFirst(),points.getLast());
                var path=points.stream().map(p->new At(p.x(),p.y()-1,p.z())).toList();
                assertEquals(relative(s,0,s.rise(),0).step(x==-1 ? -2 : 2,0,0),path.getFirst());
                assertEquals(relative(s,0,0,4),path.getLast());
                checkProgress(walk,points);
                checkProgress(walk,points.reversed());
            }
            assertEquals(cases,seen.size());
        }
    }

    @Test void groundAndElevatedReturnDoorsAcrossNegativeSeams() {
        var a=main(-1,-1,-1,-1,125);
        var provider=new MainIslands(1494,1,(x,z)->x==-1 && z==-1 ? a : null);
        var policy=towers();
        var seen=new HashSet<String>();
        int largest=0;
        for (int seed=0;seed<128 && seen.size()<12;seed++) {
            var walk=new Walk(new CourtNetwork(seed,policy,provider));
            var district=walk.district(-1,-1);
            var s=district.sockets().getFirst();
            if (!seen.add(s.turns()+"/"+s.rise())) continue;
            var old=new CourtNetwork(seed,housing(),provider).plan(-1,-1);
            assertEquals(old.structure().fittings(),district.structure().fittings());
            assertEquals(49,old.sockets().getFirst().exitY());
            var top=relative(s,0,s.rise(),0);
            assertEquals(EXIT,walk.at(top.step(0,1,0)));
            assertEquals(s.exitY(),top.y+33);
            for (int y:new int[]{49,73,97}) {
                assertEquals(y==s.exitY(),s.matches(-1,y,-1));
                assertEquals(y==s.exitY(),walk.at(new At(-1,y-32,-1))==EXIT);
                assertFalse(s.matches(0,y,-1));
            }
            var origin=relative(s,0,0,0);
            var reached=walk.distances(top);
            assertTrue(reached.containsKey(top.step(2,0,0)));
            assertTrue(reached.containsKey(top.step(-2,0,0)));
            assertSame(s,district.socketAt(-1,s.exitY(),-1));
            line(walk,top.step(-2,0,0),top);
            line(walk,top,top.step(2,0,0));
            for (int y=s.rise();y>0;y-=24) {
                for (int[] leg:new int[][]{{-4,y,-2},{-4,y,-3},{-4,y-11,-14},{-4,y-12,-15},{4,y-12,-15},
                        {4,y-12,-14},{4,y-23,-3},{4,y-24,-2}}) {
                    var pos=relative(s,leg[0],leg[1],leg[2]);
                    assertTrue(reached.containsKey(pos),()->"Stopped before "+pos+" "+s+" at "+walk.at(pos)
                            +" above "+walk.at(pos.step(0,1,0))+" lowest "+reached.keySet().stream().mapToInt(At::y).min());
                }
            }
            assertTrue(reached.containsKey(relative(s,0,0,20+s.radius())),s::toString);
            assertTrue(reached.get(origin)<=switch(s.rise()) { case 0 -> 0; case 24 -> 46; default -> 88; });
            if (s.rise()>0) {
                for (int z=-20;z<=4;z++) for (int x:new int[]{-9,-8,-7,-1,0,1,7,8,9})
                    assertTrue(reached.containsKey(relative(s,x,0,z)));
                for (int base=0;base<s.rise();base+=24) for (int i=1;i<=12;i++) for (int lane=3;lane<=5;lane++) {
                    var up=relative(s,lane,base+i,-2-i);
                    var back=relative(s,-lane,base+12+i,-15+i);
                    assertEquals(STAIR_NORTH.rotated(s.turns()),walk.at(up));
                    assertEquals(STAIR_SOUTH.rotated(s.turns()),walk.at(back));
                    assertTrue(reached.containsKey(up) && reached.containsKey(back));
                }
                assertTrue(walk.distances(origin).containsKey(top));
            }
            int total=walk.cache.values().stream().mapToInt(d->d.structure().volumes().size()).sum();
            largest=Math.max(largest,total);
        }
        assertEquals(12,seen.size());
        System.out.println("Return landings "+seen.size()+" rotation/height pairs, largest clipped network "+largest);
    }

    private static void walkReturn(Walk walk,CourtNetwork.Socket socket,List<At> local) {
        At previous=null;
        for (var point:local) {
            var here=relative(socket,point.x,point.y,point.z);
            if (previous!=null) {
                line(walk,previous,here);
                line(walk,here,previous);
            }
            previous=here;
        }
    }

    @Test void staggeredReturnsAndCrossWingDetoursStayInsideBudget() {
        var a=main(0,0,1024,1024,0);
        var source=new MainIslands(2400,1,(x,z)->x==0 && z==0 ? a : null);
        var policy=towers();
        var old=housing();
        var radii=new HashSet<Integer>();
        int largest=0;
        for (int seed=0;seed<96;seed++) {
            var walk=new Walk(new CourtNetwork(seed,policy,source));
            var district=walk.district(128,128);
            var socket=district.sockets().getFirst();
            var legacy=new CourtNetwork(seed,old,source).plan(0,0);
            assertEquals(legacy.structure().fittings(),district.structure().fittings());
            assertEquals(legacy.sockets().getFirst().turns(),socket.turns());
            assertEquals(legacy.sockets().getFirst().radius(),socket.radius());
            var at=relative(socket,0,socket.rise(),0);
            line(walk,at.step(-2,0,0),at);
            line(walk,at,at.step(2,0,0));
            largest=Math.max(largest,district.structure().volumes().size());
            assertTrue(largest<=4096);
            var approach=new ArrayList<>(List.of(new At(0,0,4)));
            if (socket.rise()==0) {
                approach.add(new At(0,0,1));
                assertEquals(legacy.structure().volumes(),district.structure().volumes());
            } else {
                approach.add(new At(0,0,0));
                for (int y=0;y<socket.rise();y+=24) {
                    approach.add(new At(4,y,0));
                    approach.add(new At(4,y+12,-16));
                    approach.add(new At(-4,y+12,-16));
                    approach.add(new At(-4,y+24,0));
                }
                approach.add(new At(-1,socket.rise(),0));
                assertEquals(QUARTZ,walk.at(relative(socket,0,socket.rise(),0)));
                for (var p:List.of(relative(socket,0,socket.rise(),-2),relative(socket,4,0,0),
                        relative(socket,-4,12,-16),relative(socket,-4,socket.rise(),0))) {
                    assertTrue(walk.clear(p));
                    assertEquals(AIR,walk.at(p.step(0,1,0)));
                }
                assertEquals(AIR,walk.at(relative(socket,0,socket.rise()+1,2)));
            }
            walkReturn(walk,socket,approach);
            int rear=socket.radius()-26,span=socket.radius()+10;
            var across=new ArrayList<>(List.of(new At(-span,36,rear)));
            if (socket.rise()==48) {
                radii.add(socket.radius());
                across.addAll(List.of(new At(-10,36,rear),new At(-10,36,12),
                        new At(10,36,12),new At(10,36,rear)));
            }
            across.add(new At(span,36,rear));
            walkReturn(walk,socket,across);
        }
        assertEquals(Set.of(16,24,32),radii);
        System.out.println("Return stairs and wing crossings, 96 seeds, all radii, largest plan "+largest);
    }

    @Test void exactEntryNeverExpandsTheChunkRequestOrChoosesTheFirstOwnerByAccident() {
        var empty=new CourtNetwork(42,towers(),null).plan(0,0);
        assertNull(empty.socketAt(128,49,128));
        for (int offset:new int[]{-3750000,-512,-16,0,128,3749984}) {
            for (int x=offset;x<offset+16;x++) {
                var main=main(0,0,x*8,-1,10);
                var other=main(0,-1,x*8,-1025,20);
                for (int rise:new int[]{0,24,48}) {
                    var socket=new CourtNetwork.Socket(main,0,16,27,rise);
                    var first=new CourtNetwork.Socket(other,1,16,27,rise);
                    var district=new CourtNetwork.District(empty.structure(),List.of(first,socket));
                    assertSame(socket,district.socketAt(x,socket.exitY(),-1));
                    assertSame(first,district.socketAt(x,first.exitY(),other.blockZ()));
                    assertNull(district.socketAt(x,50,-1));
                    assertNull(district.socketAt(x,socket.exitY(),0));
                    assertNull(district.socketAt(socket.approachX(),socket.exitY(),-1));
                    assertEquals(2,Math.abs(socket.approachX()-x));
                    assertEquals(x>>4,socket.approachX()>>4);
                }
            }
        }
        var same=main(0,0,0,0,1);
        var socket=new CourtNetwork.Socket(same,1,16,65,24);
        var aliases=new CourtNetwork.District(empty.structure(),List.of(socket,socket));
        assertThrows(IllegalStateException.class,()->aliases.socketAt(0,73,0));
    }

    @Test void closeDiagonalNeighborsShortenTheClimbIndependentlyOfVisitOrder() {
        var levels=towers().nodeLevels().orElseThrow();
        var a=main(-1,-1,-1,-1,17);
        var diagonal=main(0,0,879,879,19); // 155.56 projected, 220 horizontal steps
        var distant=main(1,1,1493,1493,21);
        var close=main(0,0,399,-1,23);
        boolean reduced=false;
        for (int seed=0;seed<64;seed++) {
            int solo=NodeStairs.rise(seed,levels,a,List.of(a));
            assertEquals(solo,NodeStairs.rise(seed,levels,a,List.of(a,distant)));
            assertEquals(0,NodeStairs.rise(seed,levels,a,List.of(close,a,distant)));
            int shorter=NodeStairs.rise(seed,levels,a,List.of(a,diagonal,distant));
            assertEquals(Math.min(24,solo),shorter);
            assertEquals(shorter,NodeStairs.rise(seed,levels,a,List.of(distant,diagonal,a)));
            reduced|=shorter<solo;
        }
        assertTrue(reduced);
    }

    @Test void bothEndpointsShareTheWalkingBudget() {
        var policy=towers();
        var a=main(-1,0,-1,32,0);
        var b=main(0,0,1493,571,1);
        var c=main(1,0,2860,83,176);
        var anchors=List.of(a,b,c);
        var source=new MainIslands(1494,1,(x,z)->z==0 && Math.abs(x)<=1 ? anchors.get(x+1) : null);
        var floors=new HashSet<Integer>();
        for (int seed:new int[]{0,1,2,5,9,13}) {
            var walk=new Walk(new CourtNetwork(seed,policy,source));
            var nodes=new ArrayList<At>();
            for (var m:anchors) {
                var s=walk.district(m.blockX(),m.blockZ()).sockets().stream().filter(k->k.main().equals(m)).findFirst().orElseThrow();
                nodes.add(relative(s,0,s.rise(),0));
                floors.add(s.exitY());
            }
            var paths=walk.distances(nodes.get(1));
            for (int i:new int[]{0,2}) {
                var m=anchors.get(i);
                double limit=2*Math.hypot(m.projectedX()-b.projectedX(),m.projectedZ()-b.projectedZ())+64;
                assertTrue(paths.containsKey(nodes.get(i)), "Missing path for seed "+seed+" among "+nodes);
                assertTrue(paths.get(nodes.get(i))<=limit);
            }
        }
        assertEquals(Set.of(49,73,97),floors);
    }

    private static CourtPolicy currentConstruction() {
        var json=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,paired(65)).getOrThrow().getAsJsonObject();
        json.addProperty("version",8);
        json.getAsJsonObject("routes").addProperty("raised_percent",70);
        return CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();
    }

    @Test void currentFurnishedConstructionConnectsEveryFamilyAndBothTravelDirections() {
        var policy=currentConstruction();
        threeAnchors(policy);
        learnedRoutes(policy);
        learnedRoutes(shaped(new CourtShape(17,2,3,30,3,3,2,1,1,2,336,0)));
    }

    private void learnedRoutes(CourtPolicy policy) {
        var anchors=List.of(main(-1,0,-1,32,0),main(0,0,1493,571,1),main(1,0,2860,83,176));
        var source=new MainIslands(1494,1,(x,z)->z==0 && Math.abs(x)<=1 ? anchors.get(x+1) : null);
        var floors=new HashSet<Integer>();
        for (int seed:new int[]{0,1,2,5,9,13}) {
            var walk=new Walk(new CourtNetwork(seed,policy,source)) {
                @Override boolean clear(At point) {
                    return super.clear(point) && at(point.step(0,1,0))!=EXIT
                            && switch(at(point)) {
                                case FITTING, BARS, CROSS_BARS, BENCH, TRIM, TROUGH, SKY -> false;
                                default -> true;
                            };
                }
            };
            var nodes=new ArrayList<At>();
            for (var main:anchors) {
                var socket=walk.district(main.blockX(),main.blockZ()).sockets().stream()
                        .filter(node->node.main().equals(main)).findFirst().orElseThrow();
                nodes.add(relative(socket,0,socket.rise(),-2));floors.add(socket.exitY());
            }
            // Approach-to-approach paths avoid live exits and hypothetical
            // fitting, rail, or trim footholds in each direction,
            // rather than a symmetric graph edge or the former C6 policy.
            for (int from=0;from<nodes.size();from++) {
                var paths=walk.distances(nodes.get(from));
                for (int to=0;to<nodes.size();to++) {
                    if(from==to || Math.abs(from-to)>1)continue;
                    var a=anchors.get(from);var b=anchors.get(to);
                    double limit=2*Math.hypot(a.projectedX()-b.projectedX(),a.projectedZ()-b.projectedZ())+64;
                    assertTrue(paths.containsKey(nodes.get(to)),"C"+policy.version()+" missing route "+seed+" "+from+" -> "+to);
                    assertTrue(paths.get(nodes.get(to))<=limit,"C"+policy.version()+" walking budget "+seed+" "+from+" -> "+to);
                }
            }
        }
        assertEquals(Set.of(49,73,97),floors);
    }

    private void threeAnchors(CourtPolicy policy) {
        var mains=List.of(main(-1,0,-1,32,0),main(0,0,1493,571,1),main(1,0,2860,83,176));
        var source=new MainIslands(1494,1,(x,z)->z==0 && Math.abs(x)<=1 ? mains.get(x+1) : null);
        var walk=new Walk(new CourtNetwork(0,policy,source));
        var reached=walk.distances(new At(-1,16,4));
        var seen=EnumSet.noneOf(CourtRooms.Family.class);
        int high=0;
        for (var a:mains) {
            var s=walk.district(a.blockX(),a.blockZ()).sockets().stream()
                    .filter(socket->socket.main().equals(a)).findFirst().orElseThrow();
            checkReviewPositions(walk,s,reached,policy.version()>=8);
            if (policy.version()>=5) verifyDirectory(walk,s,0);
            int r=s.radius(), center=20+r;
            assertFalse(reached.containsKey(relative(s,r+28,36,center-35)),"Secret bypassed");
            for (var room:CourtRooms.program(ROOMS,new SplittableRandom(a.key().seed()^0x47b3d10d7630ee4aL))) {
                var family=room.family();
                seen.add(family);
                var door=inside(s,room,0,0,0);
                var plan=walk.district(door.x,door.z).structure();
                var markers=plan.volumes().stream().filter(v->v.id().startsWith("room/") &&
                        v.box().contains(door.x&255,door.y+1,door.z&255)).toList();
                assertEquals(1,markers.size());
                assertTrue(markers.getFirst().id().startsWith("room/"+family.name().toLowerCase(Locale.ROOT)+"_"));
                assertTrue(reached.containsKey(door),room::toString);
                if (policy.version()>=5) {
                    if (family==CourtRooms.Family.GALLERY) {
                        for (int y:new int[]{0,6,12}) for (int side:new int[]{-1,1})
                            for (int x=12;x<=30;x+=6) {
                                var bed=inside(s,room,x,y,14*side);
                                assertTrue(reached.containsKey(bed),bed::toString);
                            }
                        for (int y:new int[]{6,12})
                            assertTrue(reached.containsKey(inside(s,room,23,y,0)));
                    }
                    if (family==CourtRooms.Family.RADIAL)
                        assertTrue(reached.containsKey(inside(s,room,20,6,0)));
                }
                if (!HIGH.contains(family)) continue;
                high++;
                int lane=family.width/2-2;
                var bay=inside(s,room,9,12,3-lane);
                assertTrue(reached.containsKey(bay),bay::toString);
                if (family==CourtRooms.Family.CHAPEL)
                    assertTrue(reached.containsKey(inside(s,room,22,18,lane)));
                if (family!=CourtRooms.Family.MESS) continue;
                assertTrue(reached.containsKey(inside(s,room,13,0,8)));
                assertTrue(reached.containsKey(inside(s,room,26,6,10)));
                assertEquals(IRON,walk.at(relative(s,-r-18,53,center-9)));
                assertEquals(MASONRY,walk.at(relative(s,-r-38,42,center-2)));
                assertEquals(DECK,walk.at(relative(s,-r-25,48,center-17)));
                trace(walk,s,-1,new int[][]{{22,36,1},{29,36,1}});
                trace(walk,s,-1,new int[][]{{22,36,5},{29,36,5}});
                assertTrue(reached.containsKey(inside(s,room,13,12,-7)));
                assertEquals(BENCH,walk.at(inside(s,room,3,1,4)));
                for (int x=10;x<=17;x++) {
                    for (int z:new int[]{11,15}) assertTrue(reached.containsKey(inside(s,room,x,0,z)));
                    for (int z=12;z<=14;z++) {
                        assertEquals(QUARTZ,walk.at(inside(s,room,x,1,z)));
                        for (int y=2;y<=3;y++) assertEquals(AIR,walk.at(inside(s,room,x,y,z)));
                        assertTrue(walk.at(inside(s,room,x,4,z)).solid());
                    }
                }
                for (int x:new int[]{9,18}) for (int y=1;y<=4;y++)
                    assertEquals(WOOD,walk.at(inside(s,room,x,y,13)));
            }
        }
        assertEquals(EnumSet.allOf(CourtRooms.Family.class),seen);
        assertTrue(high>=7);
        System.out.println("Construction "+policy.version()+", three anchors, "+seen.size()+" families, "+high+" high galleries, "+reached.size()+" reachable floors");
    }

    private static CourtPolicy paired(int chance) {
        var json=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,towers()).getOrThrow().getAsJsonObject();
        json.addProperty("version",7);
        json.getAsJsonObject("routes").addProperty("raised_percent",100);
        json.getAsJsonObject("routes").addProperty("paired_percent",chance);
        return CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();
    }

    @Test void wallTanksPreserveWallsRoutesLootAndEveryOtherFittingAcrossSignedSeams() {
        var old=paired(65);
        var json=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,old).getOrThrow().getAsJsonObject();
        var before=GenerationFingerprint.of(42,json,"native");
        json.addProperty("version",8);
        var corrected=CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();
        assertNotEquals(before,GenerationFingerprint.of(42,json,"native"));
        assertEquals(json,CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,corrected).getOrThrow());
        json.addProperty("version",9);
        assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).isError());
        json.addProperty("version",8);
        json.getAsJsonObject("routes").remove("paired_percent");
        assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).isError());
        var anchor=main(-1,-1,-1,-1,125);
        var provider=new MainIslands(1494,1,(x,z)->x==-1 && z==-1 ? anchor : null);
        var stalls=new HashSet<Integer>();
        var cells=new HashSet<Integer>();
        for (int seed=0;seed<80 && (cells.size()<4 || stalls.size()<4);seed++) {
            var previous=new CourtNetwork(seed,old,provider);
            var fresh=new CourtNetwork(seed,corrected,provider);
            int toilets=0;
            int turn=fresh.plan(-1,-1).sockets().getFirst().turns();
            for (int x:new int[]{-1,0}) for (int z:new int[]{-1,0}) {
                var a=previous.plan(x,z);
                var b=fresh.plan(x,z);
                assertEquals(a.crossings(),b.crossings());
                assertEquals(a.sockets(),b.sockets());
                assertEquals(a.structure().volumes(),b.structure().volumes());
                assertEquals(a.structure().fittings().keySet(),b.structure().fittings().keySet());
                for (var entry:a.structure().fittings().entrySet()) {
                    var oldFit=entry.getValue();
                    var fit=b.structure().fittings().get(entry.getKey());
                    if (oldFit.fixture()!=PrisonSpatialPlan.Fixture.TOILET) {
                        assertEquals(oldFit,fit);
                        continue;
                    }
                    toilets++;
                    assertEquals(new PrisonSpatialPlan.Fitting(oldFit.fixture(),(oldFit.facing()+2)&3,oldFit.seed()),fit);
                    if (fit.facing()==turn) stalls.add(turn);
                    else {
                        assertEquals((turn+2)&3,fit.facing());
                        cells.add(turn);
                    }
                }
            }
            assertTrue(toilets>=2);
        }
        assertEquals(Set.of(0,1,2,3),stalls);
        assertEquals(stalls,cells);
        threeAnchors(corrected);
    }

    @Test void pairedCrossingsRequireSeparateSavedSettings() {
        var policy=paired(65);
        var json=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,policy).getOrThrow().getAsJsonObject();
        var legacy=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,towers()).getOrThrow().getAsJsonObject();
        assertFalse(legacy.getAsJsonObject("routes").has("paired_percent"));
        assertEquals(policy,CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow());
        var fingerprint=GenerationFingerprint.of(42,json,"native");
        for (int chance:new int[]{-1,0,100,101}) {
            json.getAsJsonObject("routes").addProperty("paired_percent",chance);
            assertEquals(chance<0 || chance>100,CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).isError());
            assertNotEquals(fingerprint,GenerationFingerprint.of(42,json,"native"));
        }
        json.getAsJsonObject("routes").addProperty("paired_percent",65);
        json.addProperty("version",6);
        assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).isError());
        legacy.addProperty("version",7);
        assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,legacy).isError());
    }

    private static At border(DistrictRoutes.Edge e,int u,int y,int v) {
        return e.alongX() ? new At(e.x()+u,16+y,e.z()+v) : new At(e.x()-v,16+y,e.z()+u);
    }

    private static void both(Walk walk,At a,At b) {
        line(walk,a,b);
        line(walk,b,a);
    }

    @Test void allLanesConnectAcrossBothSignedBorderAxes() {
        var policy=paired(100);
        var seen=new HashSet<String>();
        for (int seed=0;seed<24;seed++) for (boolean alongX:new boolean[]{true,false}) {
            var edge=DistrictRoutes.edge(seed,policy.routes().orElseThrow(),-256,-256,alongX);
            int side=edge.rise()==6 ? edge.side() : -edge.side();
            seen.add(alongX+"/"+edge.side()+"/"+edge.rise());
            var walk=new Walk(new CourtNetwork(seed,policy,null));
            var crossing=new CourtNetwork.Crossing(edge.x(),edge.z(),alongX,side);
            // Alternate the side planned first. The connector straddles the seam.
            walk.district(-256+(alongX ? -(seed&1) : 128),-256+(alongX ? 128 : -(seed&1)));
            for (int lane=-1;lane<=1;lane++) {
                both(walk,border(edge,-24,0,lane),border(edge,24,0,lane));
                for (int direction:new int[]{-1,1}) {
                    int end=direction*24;
                    both(walk,border(edge,end+lane,0,-11),border(edge,end+lane,0,11));
                    both(walk,border(edge,end,0,side*11+lane),border(edge,0,6,side*11+lane));
                    both(walk,border(edge,end,0,-side*11+lane),border(edge,0,12,-side*11+lane));
                }
                both(walk,border(edge,lane,6,side*11),border(edge,lane,12,-side*11));
                assertEquals(DECK,walk.at(border(edge,lane,12,-side*6)));
                for (int v=-1;v<=1;v++) {
                    assertEquals(GLASS,walk.at(border(edge,lane,4,v)));
                    assertEquals(GLASS,walk.at(border(edge,lane,12,v)));
                    for (int y=5;y<12;y++) assertEquals(AIR,walk.at(border(edge,lane,y,v)));
                }
            }
            assertEquals(2,walk.cache.size());
            for (long key:walk.cache.keySet()) {
                assertTrue(walk.cache.get(key).crossings().contains(crossing));
                assertEquals(walk.cache.get(key).structure().volumes(),new CourtNetwork(seed,policy,null)
                        .plan((int)(key>>32),(int)key).structure().volumes());
            }
        }
        assertEquals(8,seen.size());
    }

    @Test void aConflictingShortcutKeepsOnlyTheFreeFlight() {
        var policy=paired(100);
        var edge=DistrictRoutes.edge(42,policy.routes().orElseThrow(),0,0,true);
        for (int blocked:new int[]{-11,11}) {
            int z=(edge.z()+blocked)*8;
            var left=main(-1,0,-1200,z,1);
            var right=main(0,0,1200,z,2);
            var islands=new MainIslands(1494,1,(x,k)->k!=0 ? null : x==-1 ? left : x==0 ? right : null);
            var walk=new Walk(new CourtNetwork(42,policy,islands));
            both(walk,border(edge,-140,0,blocked),border(edge,140,0,blocked));
            for (int u:new int[]{-1,0}) {
                assertTrue(walk.clear(border(edge,u,edge.rise(),-blocked)));
                assertFalse(walk.clear(border(edge,u,edge.rise(),blocked)));
                assertNotEquals(GLASS,walk.at(border(edge,u,4,0)));
                assertTrue(walk.district(u,edge.z()).crossings().stream()
                        .noneMatch(c->c.x()==edge.x() && c.z()==edge.z()));
            }
        }
    }

    @Test void zeroPairedWeightPreservesSingleFlyoversExactly() {
        var disabled=paired(0);
        var json=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,disabled).getOrThrow().getAsJsonObject();
        json.addProperty("version",6);
        json.getAsJsonObject("routes").remove("paired_percent");
        var old=CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();
        var mixed=paired(65);
        int pairs=0;
        for (int seed=0;seed<32;seed++) {
            var previous=new CourtNetwork(seed,old,null).plan(0,-1);
            var current=new CourtNetwork(seed,disabled,null).plan(0,-1);
            assertEquals(previous.structure().volumes(),current.structure().volumes());
            assertTrue(current.crossings().isEmpty());
            pairs+=new CourtNetwork(seed,mixed,null).plan(0,-1).crossings().size();
        }
        assertTrue(pairs>0 && pairs<128);
        System.out.println("Paired crossings "+pairs+" of 128 eligible borders");
    }

    private static Map<PrisonSpatialPlan.Box,String> roomPositions(CourtNetwork.District district) {
        var positions=new HashMap<PrisonSpatialPlan.Box,String>();
        for (var v:district.structure().volumes()) if (v.id().startsWith("room/")) {
            // The numeric suffix is the emission index and changes with earlier branches.
            assertNull(positions.put(v.box(),v.id().substring(5,v.id().lastIndexOf('_'))));
        }
        assertFalse(positions.isEmpty());
        return positions;
    }

    @Test void signedCourtForgeHasTwoClearWorkPositionsAndAnUnbrokenStationAisle() {
        var main=new MainIslands.Main(new MainIslands.Key(-1,-1,-8873030937532691034L),
                -1115,375,-1361,-2344,-34,-2587,114,784,-135);
        var source=new MainIslands(2048,1,(x,z)->x==-1 && z==-1 ? main : null);
        var json=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,towers()).getOrThrow().getAsJsonObject();
        json.addProperty("version",7);
        json.getAsJsonObject("routes").addProperty("paired_percent",65);
        var policy=CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();
        var walk=new Walk(new CourtNetwork(42,policy,source));
        var district=walk.district(-140,-171);
        var owner=district.sockets().getFirst();
        assertEquals(73,owner.exitY());
        var door=RoomDirectory.doors(owner,42,ROOMS,RoomDirectory.Level.UPPER).get(1);
        assertEquals("forge",door.family());
        var start=standingFloor(door.entrance());
        assertEquals(new At(-168,82,-196),start);
        var turn=start.step(-4,0,0);
        var peer=turn.step(0,0,6);
        line(walk,start,turn);
        line(walk,turn,peer);
        line(walk,peer,peer.step(-11,0,0));
        var stations=List.of(PrisonSpatialPlan.Fixture.FURNACE,PrisonSpatialPlan.Fixture.SMITH,
                PrisonSpatialPlan.Fixture.ANVIL);
        for (int i=0;i<stations.size();i++) {
            var station=peer.step(-1-i*5,1,2);
            assertEquals(FITTING,walk.at(station));
            assertEquals(AIR,walk.at(station.step(0,0,-1)));
            var point=new PrisonSpatialPlan.Point(station.x&255,station.y,station.z&255);
            assertEquals(stations.get(i),district.structure().fittings().get(point).fixture());
        }
    }

    @Test void mixedCrossingsLeaveExitsRoomsAndFixturesAtTheirOriginalPositions() {
        var previous=towers();
        var json=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,previous).getOrThrow().getAsJsonObject();
        json.addProperty("version",7);
        json.getAsJsonObject("routes").addProperty("paired_percent",65);
        var active=CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();
        assertEquals(new RoutePolicy(32,70,50,Optional.of(65)),active.routes().orElseThrow());
        int count=0,largest=0;
        for (int seed=0;seed<64;seed++) {
            var anchor=main(0,0,1024,1024,seed+32);
            var provider=new MainIslands(1494,1,(x,z)->x==0 && z==0 ? anchor : null);
            var old=new CourtNetwork(seed,previous,provider).plan(0,0);
            var district=new CourtNetwork(seed,active,provider).plan(0,0);
            assertEquals(old.sockets(),district.sockets());
            assertEquals(old.structure().fittings(),district.structure().fittings());
            assertEquals(roomPositions(old),roomPositions(district));
            if (district.crossings().isEmpty()) assertEquals(old.structure().volumes(),district.structure().volumes());
            for (var c:district.crossings()) {
                int x=(c.x()>>8)==0 ? c.x() : c.x()-1;
                int z=(c.z()>>8)==0 ? c.z() : c.z()-1;
                assertEquals(GLASS,district.structure().materialAt(x,28,z));
            }
            count+=district.crossings().size();
            largest=Math.max(largest,district.structure().volumes().size());
        }
        assertTrue(count>0 && count<256);
        assertTrue(largest<=4096);
        System.out.println("Mixed crossings "+count+" in 64 furnished districts, largest plan "+largest);
    }

    // Keep the actual first-person camera starts off stairs, fittings and
    // triggers. Use local floor coordinates, one below the observer's feet.
    private static void camera(Walk walk, At floor, String scene) {
        var material=walk.at(floor);
        assertTrue(material.solid() && material!=FITTING && !material.name().startsWith("STAIR_"),
                () -> scene+" unsupported "+floor+" on "+material);
        for (int rise : new int[]{1,2})
            assertEquals(AIR,walk.at(floor.step(0,rise,0)), () -> scene+" blocked "+floor);
    }

    @Test void galleryTourSupportsEveryReturnHeightAndHousingView() {
        var anchor=main(-1,-1,-1,-1,125);
        var provider=new MainIslands(1494,1,(x,z)->x==-1 && z==-1 ? anchor : null);
        var policy=paired(65);
        var views=new HashSet<String>();
        var exits=new HashSet<String>();
        for (int seed=0;seed<80;seed++) {
            var walk=new Walk(new CourtNetwork(seed,policy,provider));
            var socket=walk.district(-1,-1).sockets().getFirst();
            exits.add(socket.turns()+"/"+socket.rise());
            int r=socket.radius(), center=20+r;
            camera(walk,relative(socket,0,socket.rise(),socket.rise()==0 ? 4 : -2),"exit");
            if (socket.rise()>0) {
                camera(walk,relative(socket,4,0,0),"return-stairs");
                camera(walk,relative(socket,-4,12,-16),"return-turn");
                camera(walk,relative(socket,-4,socket.rise(),0),"return-descent");
            }
            camera(walk,relative(socket,-r-13,6,center),"housing");
            camera(walk,relative(socket,r+14,6,center),"opposite-housing");
            camera(walk,relative(socket,-r-25,36,center-2),"mess-hatch");
            camera(walk,relative(socket,-r-38,42,center),"mess-flight");
            camera(walk,relative(socket,-r-25,48,center-17),"mess-overlook");
            for (var wing:HousingSurvey.local(socket,seed,policy.rooms().orElseThrow())) {
                var gallery=wing.family().equals("gallery");
                if (!gallery && !wing.family().equals("radial")) continue;
                views.add(wing.family()+"/"+wing.side());
                var lower=wing.point(gallery ? 2 : 14,0,0);
                var upper=gallery ? wing.point(23,12,0) : wing.point(20,6,-6);
                for (var p:List.of(lower,upper))
                    camera(walk,new At(p.x(),p.y()-1,p.z()),wing.toString());
            }
        }
        assertEquals(12,exits.size());
        assertEquals(Set.of("gallery/-1","gallery/1","radial/-1","radial/1"),views);
    }

    @Test void pairedCrossingsLeaveAllFurnishedRoomsReachable() {
        threeAnchors(paired(100));
    }

    @Test void varyingBordersConnectThroughBothFlightsWithoutAnIsland() {
        var rises=new HashSet<Integer>();
        var apertures=new HashSet<Integer>();
        for (int seed=0;seed<6;seed++) {
            var policy=connected(100,100);
            var walk=new Walk(new CourtNetwork(seed,policy,null));
            var reached=walk.distances(new At(128,16,128));
            assertTrue(reached.containsKey(new At(-128,16,128)));
            assertTrue(reached.containsKey(new At(128,16,-128)));
            for (boolean alongX:new boolean[]{true,false}) {
                var e=DistrictRoutes.edge(seed,policy.routes().get(),0,0,alongX);
                rises.add(e.rise());
                apertures.add(alongX ? e.z() : e.x());
                for (int i=-24;i<=24;i++) for (int lane=-1;lane<=1;lane++) {
                    int v=e.side()*11+lane;
                    int height=Math.clamp(23-Math.abs(i),0,e.rise());
                    var at=new At(e.x()+(alongX?i:-v),16+height,e.z()+(alongX?v:i));
                    assertTrue(reached.containsKey(at),()->"Raised crossing "+e+" broken at "+at);
                    assertTrue(reached.containsKey(new At(e.x()+(alongX?i:lane),16,e.z()+(alongX?lane:i))));
                }
            }
        }
        assertEquals(Set.of(6,12),rises);
        assertTrue(apertures.size()>=6);
        var low=new CourtNetwork(0,connected(0,0),null).plan(0,0).structure();
        assertFalse(low.volumes().stream().anyMatch(v->v.id().startsWith("transfer_")));
    }

    @Test void connectedDistrictsRetainLearnedJourneysAndReserveBothSidesOfTheEdge() {
        var mains=List.of(main(-1,0,-1,32,1),main(0,0,1493,571,2),main(1,0,2860,83,3));
        var provider=new MainIslands(1494,1,(x,z)->z==0 && Math.abs(x)<=1 ? mains.get(x+1) : null);
        var start=new At(mains.get(1).blockX(),16,mains.get(1).blockZ());
        for (long seed:new long[]{0,3,19,42,56,80}) {
            var world=new Walk(new CourtNetwork(seed,connected(100,50),provider));
            var reached=world.distances(start);
            for (var a:mains) {
                var node=new At(a.blockX(),16,a.blockZ());
                assertTrue(reached.containsKey(node),node::toString);
                assertTrue(reached.get(node)<=2*Math.hypot(a.projectedX()-mains.get(1).projectedX(),
                        a.projectedZ()-mains.get(1).projectedZ())+64,"Detour to "+node);
            }
            assertTrue(reached.containsKey(new At(-128,16,128)));
            assertTrue(reached.containsKey(new At(384,16,128)));
        }
        // A chamber beside a shared aperture vetoes the entire optional
        // transfer. The opposite region must see exactly the same veto.
        var policy=connected(100,100);
        var edge=DistrictRoutes.edge(42,policy.routes().get(),0,0,true);
        var near=main(0,0,16,edge.z()*8,8);
        var isolated=new MainIslands(2400,1,(x,z)->x==0 && z==0 ? near : null);
        var world=new Walk(new CourtNetwork(42,policy,isolated));
        for (int dx:new int[]{-1,0}) for (int side:new int[]{-11,11}) {
            assertNotEquals(DETAIL,world.at(new At(dx,16+edge.rise(),edge.z()+side)));
            var plan=world.district(dx,edge.z()).structure();
            int x=dx&255;
            assertFalse(plan.volumes().stream().anyMatch(v->v.id().startsWith("transfer_upper")
                    && v.box().column(x,edge.z()+side)));
        }
    }

    @Test void cellStylesRespectCharacterAndNeverRepeat() {
        for (int seed=0;seed<200;seed++) {
            var random=new SplittableRandom(seed);
            int roll=random.nextInt(100);
            var rooms=CourtRooms.program(ROOMS,new SplittableRandom(seed));
            var focus=roll<40 ? CourtRooms.Family.DORM : roll<80 ? CourtRooms.Family.DOUBLE : CourtRooms.Family.ISOLATION;
            var housing=rooms.stream().map(CourtRooms.Room::family).filter(f->switch(f) {
                case DORM, DOUBLE, ISOLATION, GALLERY, SPLIT, RADIAL -> true;
                default -> false;
            }).toList();
            assertTrue(housing.contains(focus));
            assertTrue(housing.size()==2 || housing.size()==3);
            assertEquals(housing.size(),new HashSet<>(housing).size());
        }
    }

    @Test void noPhantomDestinationsOrAmbiguousCapacity() {
        var empty=new CourtNetwork(0,POLICY,null).plan(-3,1);
        assertTrue(empty.sockets().isEmpty());
        assertTrue(empty.structure().standable(new PrisonSpatialPlan.Point(128,16,255)));
        var duplicate = new MainIslands(1500,1,(x,z)->z==0 && (x==0 || x==1) ? main(x,z,1500,0,x) : null);
        assertThrows(IllegalStateException.class,()->new CourtNetwork(0,POLICY,duplicate).plan(0,0));
    }

    private static CourtPolicy shaped(CourtShape shape) {
        var json=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,currentConstruction()).getOrThrow().getAsJsonObject();
        json.addProperty("version",shape.program()!=null?(shape.program().regionPitch().isPresent()?12:11):shape.dressing().isPresent()?10:9);
        assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).error().isPresent());
        json.add("shape",CourtShape.CODEC.encodeStart(JsonOps.INSTANCE,shape).getOrThrow());
        var result=CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();
        json.addProperty("version",8);
        assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).error().isPresent());
        return result;
    }

    @Test void shapedRoutes() {
        var a=main(-1,0,-1,32,0);
        var source=new MainIslands(2400,1,(x,z)->x==-1 && z==0 ? a : null);
        for (var shape:List.of(new CourtShape(17,2,3,30,3,3,2,1,1,2,336,0),
                new CourtShape(32,5,6,24,9,13,4,3,2,4,448,153),
                new CourtShape(10,1,2,12,4,7,0,0,0,0,336,27),
                new CourtShape(24,4,4,36,7,6,3,2,1,3,384,97),layered(FULL),
                new CourtShape(17,2,3,30,3,3,2,1,1,2,336,0,Optional.of(FULL)))) {
            var policy=shaped(shape);
            for (int seed:new int[]{0,1,2,42}) {
                var walk=new Walk(new CourtNetwork(seed,policy,source)) {
                    @Override boolean clear(At point) {
                        return super.clear(point) && at(point.step(0,1,0))!=EXIT && switch(at(point)) {
                            case FITTING,BARS,CROSS_BARS,BENCH,TRIM,TROUGH,SKY -> false;
                            default -> true;
                        };
                    }
                };
                var district=walk.district(-1,4);
                var socket=district.sockets().getFirst();
                var summary=district.summaries().getFirst();
                var start=relative(socket,0,0,2);
                var reached=walk.distances(start,-150,150,-150,150);
                var rooms=new ShapedRooms(shape,socket.radius()).program(ROOMS,CourtRooms.roomRandom(seed));
                assertEquals(rooms.size(),summary.rooms());
                for (var room:rooms) {
                    var door=relative(socket,room.side()*(socket.radius()+shape.door()),room.floor(),
                            20+socket.radius()+room.center());
                    assertTrue(reached.containsKey(door),seed+" "+shape+" "+door+" "+room);
                }
                for (var band:RoomDirectory.Level.available(socket)) {
                    for (var door:RoomDirectory.doors(socket,seed,ROOMS,band)) {
                        checkProgress(walk,door.route());
                        checkProgress(walk,door.route().reversed());
                        var pos=door.entrance();
                        var d=walk.district(pos.x(),pos.z());
                        assertTrue(CourtInspection.describe(d,seed,ROOMS,pos.x(),pos.y()+32,pos.z()).contains(door.name()));
                        assertTrue(CourtInspection.nearby(d.structure(),pos.x(),pos.y()+32,pos.z()).startsWith("Y"+(pos.y()+32)+" "));
                    }
                }
                System.out.println(seed+" "+summary+" reached "+reached.size());
            }
        }
    }

    @Test void shapedOrdersAndLimits() {
        var a=main(-1,0,-1,32,0);
        var source=new MainIslands(2400,1,(x,z)->x==-1 && z==0 ? a : null);
        for (int seed=0;seed<64;seed++) {
            var shape=new CourtShape(32,5,6,12+seed%17,3+seed%7,3+seed%8,4,3,2,4,448,153);
            var network=new CourtNetwork(seed,shaped(shape),source);
            var west=network.plan(-1,0);
            var east=network.plan(0,0);
            assertEquals(east.structure().volumes(),network.plan(0,0).structure().volumes());
            assertEquals(west.structure().volumes(),network.plan(-1,0).structure().volumes());
            assertEquals(west.sockets().getFirst(),east.complexes().getFirst());
            assertTrue(east.sockets().isEmpty());
            assertTrue(west.summaries().getFirst().rooms()<=32);
        }
    }

    @Test void galleryDividerMeetsTheTransverseFlightWithoutChangingSavedEight() {
        var main=new MainIslands.Main(new MainIslands.Key(0,2,1795058285171725702L),
                1709,478,5813,821,58,4989,2597,898,6637);
        var source=new MainIslands(2400,1,(x,z)->x==0 && z==2 ? main : null);
        var before=new Walk(new CourtNetwork(42,currentConstruction(),source));
        // World Y120 includes the 32-block profile offset.
        var gap=new At(168,88,766);
        assertEquals(TRIM,before.at(gap.step(-1,0,0)));
        assertEquals(TRIM,before.at(gap.step(1,0,0)));
        assertEquals(AIR,before.at(gap));
        assertEquals(TRIM,before.at(gap.step(0,1,0)));

        var policy=shaped(new CourtShape(17,3,3,30,3,3,2,1,1,2,336,0));
        var after=new Walk(new CourtNetwork(42,policy,source));
        var owner=after.district(213,726).sockets().getFirst();
        var gallery=owner.program(42,ROOMS).stream().filter(r->r.family()==CourtRooms.Family.GALLERY)
                .findFirst().orElseThrow();
        int side=gallery.side(),floor=gallery.floor()+6,center=20+owner.radius()+gallery.center();
        int u=owner.radius()+owner.doorDepth();
        for (int x=8;x<=10;x++)
            assertEquals(TRIM,after.at(relative(owner,side*(u+x),floor,center-4)),"gallery divider "+x);
        for (int z=-7;z<=-5;z++)
            assertTrue(after.clear(relative(owner,side*(u+9),floor,center+z)));
    }

    @Test void previewEnvelopesMatchActualClippedShells() {
        var a=main(-1,0,-1,32,0);
        var source=new MainIslands(2400,1,(x,z)->x==-1 && z==0 ? a : null);
        var rotations=new HashSet<Integer>();
        int repeats=0,doors=0;
        for (var policy:List.of(currentConstruction(),shaped(new CourtShape(32,5,6,24,9,13,4,3,2,4,448,153)),shaped(layered(FULL)))) {
            var settings=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,policy).getOrThrow().getAsJsonObject();
            for (int seed=0;seed<12;seed++) {
                var network=new CourtNetwork(seed,policy,source);
                var seen=new HashMap<String,PrisonPieces.Piece>();
                for (int x=-1;x<=0;x++) for (int z=0;z>=-1;z--) {
                    var d=network.plan(x,z);
                    var pieces=PrisonPieces.describe(d,seed,policy,32,x,z);
                    var shells=new HashSet<String>();
                    for (var v:d.structure().volumes()) {
                        String name=v.id().substring(0,v.id().lastIndexOf('_'));
                        if (name.startsWith("room/") || name.equals("cap_and_walls") || name.equals("annex"))
                            assertTrue(shells.add(name+v.box()));
                    }
                    for (var piece:pieces) {
                        rotations.add(piece.turns());
                        var prior=seen.putIfAbsent(piece.id(),piece);
                        if (prior!=null) {assertEquals(prior,piece);repeats++;}
                        for (var field:piece.controls()) {
                            var value=settings;
                            var keys=field.split("[.]");
                            for (int i=0;i<keys.length-1;i++) value=value.getAsJsonObject(keys[i]);
                            assertTrue(value.has(keys[keys.length-1]),field);
                        }
                        var b=piece.bounds();
                        var clip=new PrisonSpatialPlan.Box(Math.max(0,b.minX()-x*256),b.minY()-32,Math.max(0,b.minZ()-z*256),
                                Math.min(256,b.maxX()-x*256),b.maxY()-32,Math.min(256,b.maxZ()-z*256));
                        String name=piece.kind().equals("room") ? "room/"+piece.family()
                                : piece.family().equals("primary") ? "cap_and_walls" : "annex";
                        assertTrue(shells.remove(name+clip),piece::toString);
                        var door=piece.door();
                        if (door!=null && door.x()>>8==x && door.z()>>8==z) {
                            assertEquals(b.minY()+1,door.y());
                            assertEquals(AIR,d.structure().materialAt(door.x()&255,door.y()-32,door.z()&255));
                            doors++;
                        }
                    }
                    assertTrue(shells.isEmpty(),shells::toString);
                }
            }
        }
        assertEquals(4,rotations.size());
        assertTrue(repeats>0 && doors>0);
    }

    private static final Dressing FULL=new Dressing(100,100,42,2048,8,16);

    private static CourtShape layered(Dressing d) {
        return new CourtShape(32,5,6,24,9,13,4,3,2,4,448,153,Optional.of(d));
    }

    @Test void reservationsAndIndependentDressingStreams() {
        var a=main(-1,0,-1,32,0);
        var source=new MainIslands(2400,1,(x,z)->x==-1 && z==0 ? a : null);
        int maxFits=0,maxProcessing=0,maxBoxes=0,maxChunk=0,extras=0;
        var families=EnumSet.noneOf(CourtRooms.Family.class);
        for (int seed=0;seed<48;seed++) {
            var rich=new CourtNetwork(seed,shaped(layered(FULL)),source);
            var bare=new CourtNetwork(seed,shaped(layered(new Dressing(0,0,0,0,0,0))),source);
            var first=rich.plan(-1,0);
            var socket=first.sockets().getFirst();
            for (var room:socket.program(seed,ROOMS)) families.add(room.family());
            int fits=0,processing=0,caches=0,blocks=0,lamps=0,extra=0;
            for (int x=-1;x<=0;x++) for (int z=0;z>=-1;z--) {
                var full=rich.plan(x,z);
                var baseline=bare.plan(x,z);
                assertEquals(baseline.summaries(),full.summaries());
                var structure=full.structure();
                for (var e:baseline.structure().fittings().entrySet())
                    assertEquals(e.getValue(),structure.fittings().get(e.getKey()));
                var chunk=new HashMap<Integer,Integer>();
                for (var e:structure.fittings().entrySet()) {
                    fits++;
                    var p=e.getKey();
                    maxChunk=Math.max(maxChunk,chunk.merge((p.x()>>4)*16+(p.z()>>4),1,Integer::sum));
                    var role=e.getValue().fixture();
                    if (role.cache()) caches++;
                    if (role==PrisonSpatialPlan.Fixture.STOVE || role==PrisonSpatialPlan.Fixture.FURNACE) processing++;
                    if (!baseline.structure().fittings().containsKey(p)) {
                        assertEquals(PrisonSpatialPlan.Fixture.TABLE,role);
                        extra++;
                    }
                }
                maxBoxes=Math.max(maxBoxes,structure.volumes().size());
                for (var v:structure.volumes()) if (v.id().startsWith("detail/")) {
                    var b=v.box();
                    blocks+=(b.maxX()-b.minX())*(b.maxY()-b.minY())*(b.maxZ()-b.minZ());
                    if (v.material()==LIGHT) lamps++;
                }
                if (x==-1 && z==0) assertEquals(first.structure().volumes(),structure.volumes());
            }
            assertTrue(fits<=64 && processing<=16 && caches<=16 && blocks>0 && blocks<=2048 && lamps<=16 && extra<=8);
            maxFits=Math.max(fits,maxFits); maxProcessing=Math.max(processing,maxProcessing);
            extras+=extra;
        }
        System.out.println("C10 max fittings "+maxFits+" processing "+maxProcessing+" chunk fittings "+maxChunk+
                " clipped volumes "+maxBoxes+" extras "+extras+" families "+families);
        assertTrue(extras>0);
        assertEquals(EnumSet.allOf(CourtRooms.Family.class),families);
    }

    private static Dressing occupied() {
        var rules=new HashMap<String,RoomProgram.Rule>();
        for(var f:CourtRooms.Family.values()) rules.put(RoomProgram.id(f),new RoomProgram.Rule(7,35,3,"tools"));
        for(var name:List.of("pantry","changing","holding","interview","loading","plant","exercise",
                "recreation","morgue","evidence","lift")) rules.put(name,new RoomProgram.Rule(0,35,2,"food"));
        return new Dressing(100,100,42,2048,8,16,Optional.of(new RoomProgram(100,14,60,100,100,100,3,100,5,rules)));
    }

    @Test void regionalProfilesPreserveRoutesAndCoverEveryKitchenRole() {
        var rules=occupied().program().orElseThrow().rooms();
        var settings=new Dressing(100,100,42,2048,8,16,Optional.of(
                new RoomProgram(100,50,60,100,100,100,3,100,5,rules,Optional.of(768))));
        var a=main(-1,0,-1,32,0);
        var source=new MainIslands(2400,1,(x,z)->x==-1 && z==0 ? a : null);
        var policy=shaped(new CourtShape(17,2,3,30,3,3,2,1,1,2,336,0,Optional.of(settings)));
        var roles=EnumSet.noneOf(PrisonSpatialPlan.Fixture.class);
        var names=new HashSet<String>();
        for(int seed=0;seed<32;seed++) {
            var network=new CourtNetwork(seed,policy,source);
            var field=CourtRegion.sample(seed,a.blockX(),a.blockZ(),768);
            names.add(field.character());
            for(int x=-1;x<=0;x++) for(int z=-1;z<=0;z++) {
                var d=network.plan(x,z);
                assertEquals(field.height(),d.complexes().getFirst().height());
                var region=PrisonRegions.describe(d,seed,policy).getFirst();
                assertEquals(field.character(),region.character());
                assertEquals(field.height(),region.height());
                d.structure().fittings().values().forEach(f->roles.add(f.fixture()));
                PrisonProgram.describe(d,seed,policy,32,x,z);
            }
        }
        assertEquals(Set.of("housing","institution","abyss","machinery"),names);
        assertTrue(roles.containsAll(List.of(PrisonSpatialPlan.Fixture.WOK,PrisonSpatialPlan.Fixture.RACK,PrisonSpatialPlan.Fixture.OIL)));
        checkFaces(settings);
    }

    @Test void occupiedCompositionAndPersonalStores() {
        var a=main(-1,0,-1,32,0);
        var source=new MainIslands(2400,1,(x,z)->x==-1 && z==0 ? a : null);
        var policy=shaped(layered(occupied()));
        var config=policy.shape().orElseThrow().program();
        var wings=new TreeSet<String>();
        var families=new TreeSet<String>();
        int[] amounts=new int[4];
        int maintained=0,count=0,chests=0;
        for(int seed=0;seed<64;seed++) {
            var network=new CourtNetwork(seed,policy,source);
            var socket=network.plan(-1,0).sockets().getFirst();
            var program=socket.program(seed,ROOMS);
            for(var room:program) {
                var state=config.resolve(seed^socket.main().key().seed(),room);
                if(!state.attachment().isEmpty()) wings.add(state.attachment());
                families.add(RoomProgram.id(room.family()));
                if(state.condition().equals("staffed")) maintained++;
                count++;
            }
            int stores=0,positions=0;
            var seen=new HashMap<String,PrisonProgram.Room>();
            for(int x=-1;x<=0;x++) for(int z=-1;z<=0;z++) {
                var district=network.plan(x,z);
                var overlay=PrisonProgram.describe(district,seed,policy,32,x,z);
                overlay.rooms().forEach((key,value)->{
                    var prior=seen.putIfAbsent(key,value);
                    if(prior!=null) assertEquals(prior,value);
                });
                var fits=district.structure().fittings();
                assertEquals(fits.size(),overlay.equipment().size());
                positions+=fits.size();
                for(var fit:fits.values()) if(fit.fixture().cache()) {
                    stores++;
                    if(fit.chest()) chests++;
                    assertTrue(fit.table().startsWith("stores/"));
                    amounts[Integer.parseInt(fit.table().substring(fit.table().length()-1))]++;
                }
            }
            assertTrue(positions<=64 && stores<=16);
        }
        System.out.println("C11 rooms="+count+" maintained="+maintained+" families="+families+
                " attachments="+wings+" stores="+Arrays.toString(amounts)+" chests="+chests);
        assertEquals(11,wings.size());
        assertEquals(26,families.size());
        assertTrue(chests>0 && amounts[0]>amounts[1] && amounts[1]>amounts[2] && amounts[2]>amounts[3]);
    }

    @Test void occupiedWorkFacesAndRoutes() { checkFaces(occupied()); }
    @Test void dressedWorkFacesAndRoutes() { checkFaces(FULL); }
    private void checkFaces(Dressing options) { checkFaces(options,false); }

    private static CourtPolicy interiors(CourtPolicy old) {
        var json=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,old).getOrThrow().getAsJsonObject();
        json.addProperty("version",13);
        return CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();
    }

    private static CourtPolicy originalAbyssPolicy() {
        var settings=new Dressing(100,100,42,2048,8,16,Optional.of(
                new RoomProgram(100,50,60,100,100,100,3,100,5,occupied().program().orElseThrow().rooms(),Optional.of(768))));
        return interiors(shaped(new CourtShape(17,2,3,30,3,3,2,1,1,2,336,0,Optional.of(settings))));
    }

    private static CourtPolicy abyssPolicy(CourtPolicy old) {
        var json=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,old).getOrThrow().getAsJsonObject();
        json.addProperty("version",14);
        return CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();
    }

    @Test void distantTilesExactlyCoverAbyssAndNeighbor() {
        var a=main(0,2,1709,5813,1709L);
        var network=new CourtNetwork(42,abyssPolicy(originalAbyssPolicy()),new MainIslands(2400,1,(x,z)->x==0 && z==2 ? a:null));
        for (int dz:new int[]{2,3}) {
            var plan=network.plan(0,dz).structure();
            var covered=new BitSet(65536);
            int[] tiles={0};
            for (int cx=0;cx<16;cx++) for (int cz=0;cz<16;cz++) {
                plan.columnTiles(cx,cz,(left,near,right,far,runs)->{
                    assertTrue(left<right && near<far && left>=0 && near>=0 && right<=256 && far<=256);
                    tiles[0]++;
                    for (int x=left;x<right;x++) for (int z=near;z<far;z++) {
                        int index=x*256+z;
                        assertFalse(covered.get(index));
                        covered.set(index);
                        assertEquals(plan.column(x,z),runs);
                    }
                });
            }
            assertEquals(65536,covered.cardinality());
            assertTrue(tiles[0]<32768,"Expected repeated columns in the upper court");
            System.out.println("C14 district 0,"+dz+" tiles="+tiles[0]+" columns="+covered.cardinality());
        }
    }

    @Test void shapedCachesUseRevisionSpecificTables() {
        var json=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,abyssPolicy(originalAbyssPolicy())).getOrThrow().getAsJsonObject();
        var a=main(0,2,1709,5813,1709L);
        for(int version:List.of(15,16,17)) {
            json.addProperty("version",version);
            var policy=CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();
            var network=new CourtNetwork(42,policy,new MainIslands(2400,1,(x,z)->x==0 && z==2 ? a:null));
            var district=network.plan(0,2);
            var pieces=PrisonPieces.describe(district,42,policy,32,0,2);
            var program=PrisonProgram.describe(district,42,policy,32,0,2);
            assertFalse(pieces.isEmpty());
            assertFalse(program.rooms().isEmpty());
            assertEquals(district.structure().fittings().size(),program.equipment().size());
            assertFalse(PrisonDetails.describe(district,pieces,32,0,2).items().isEmpty());
            var region=PrisonRegions.describe(district,42,policy).getFirst();
            assertEquals("abyss",region.character());
            assertEquals(449,region.height());
            int seen=0;
            for(int dx=0;dx<=1;dx++) for(int dz=2;dz<=3;dz++)
                for(var fit:network.plan(dx,dz).structure().fittings().values()) if(fit.fixture().cache()) {
                    assertTrue(fit.table().startsWith(version==17?"provisions/":version==16?"reserves/":"stores/"));
                    if(version==17) {
                        assertEquals(fit.table().endsWith("_3"),fit.shulker());
                        if(fit.table().endsWith("_0")) assertTrue(fit.chest() || fit.pot());
                        if(fit.table().endsWith("_2")) assertFalse(fit.pot());
                    } else assertEquals(version==16 && fit.table().endsWith("_2"),fit.pot());
                    assertFalse(fit.chest() && fit.pot());
                    seen++;
                }
            assertTrue(seen>0);
        }
    }

    @Test void fractionalScoresKeepRoomCaps() {
        var rules=abyssPolicy(originalAbyssPolicy()).shape().orElseThrow().dressing().orElseThrow().program().orElseThrow();
        var map=new HashMap<>(rules.rooms());
        map.put("kitchen",new RoomProgram.Rule(7,50,2,"food",1825));
        var program=new RoomProgram(65,14,60,54,35,55,3,120,4,map);
        int paid=0;
        for(int i=0;i<10000;i++) {
            int tier=program.stock("kitchen","abandoned",i,false);
            assertTrue(tier<=2);
            if(tier>0) paid++;
            assertTrue(program.stock("kitchen","worn",i,false)>0);
        }
        assertTrue(paid>4700 && paid<5150);
    }

    @Test void hiddenStock() {
        var rules=abyssPolicy(originalAbyssPolicy()).shape().orElseThrow().dressing().orElseThrow().program().orElseThrow();
        var map=new HashMap<>(rules.rooms());
        map.put("maintenance",new RoomProgram.Rule(6,45,3,"tools"));
        var program=new RoomProgram(65,14,60,54,35,55,3,120,4,map);
        var counts=new int[4];
        for(int i=0;i<10000;i++) {
            var key=i*0x9e3779b97f4a7c15L;
            var tier=program.stock("maintenance","abandoned",key,true);
            counts[tier]++;
            assertEquals(program.tier("maintenance","abandoned",key),program.stock("maintenance","abandoned",key,false));
        }
        assertEquals(0,counts[0]+counts[1]);
        assertTrue(counts[3]>2300 && counts[3]<2700);
        assertEquals(0,new RoomProgram(65,14,60,54,35,55,3,0,4,map).stock("maintenance","staffed",42,true));
    }

    @Test void furnitureSupports() {
        var json=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,abyssPolicy(originalAbyssPolicy())).getOrThrow().getAsJsonObject();
        json.addProperty("version",15);
        var policy=CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();
        var found=new HashSet<CourtRooms.Family>();
        for(int i=0;i<72 && found.size()<3;i++) {
            var a=main(0,2,1709,5813,1709L+i);
            var src=new MainIslands(2400,1,(x,z)->x==0 && z==2 ? a:null);
            var walk=new Walk(new CourtNetwork(42,policy,src));
            var socket=walk.district(213,726).sockets().getFirst();
            for(var room:socket.program(42,policy.rooms().orElseThrow())) {
                switch(room.family()) {
                    case CHECKPOINT -> {
                        for(int x:new int[]{3,8}) assertEquals(IRON,walk.at(inside(socket,room,x,2,2)));
                        assertEquals(BARS.rotated(socket.turns()),walk.at(inside(socket,room,5,2,2)));
                    }
                    case LAUNDRY -> {
                        for(int x:new int[]{3,17}) assertEquals(IRON,walk.at(inside(socket,room,x,4,-6)));
                        assertEquals(BARS.rotated(socket.turns()),walk.at(inside(socket,room,5,4,-6)));
                    }
                    case DORM -> {
                        for(int side:new int[]{-1,1}) {
                            assertEquals(WOOD,walk.at(inside(socket,room,4,2,7*side)));
                            assertEquals(IRON,walk.at(inside(socket,room,4,3,6*side)));
                            assertEquals(COT,walk.at(inside(socket,room,4,4,6*side)));
                        }
                    }
                    default -> { continue; }
                }
                found.add(room.family());
            }
        }
        assertEquals(3,found.size(),found.toString());
    }

    @Test void gantryClearance() {
        var legacy=abyssPolicy(originalAbyssPolicy());
        var json=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,legacy).getOrThrow().getAsJsonObject();
        json.addProperty("version",15);
        var policy=CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();
        var turns=new HashSet<Integer>();
        for(int i=0;i<32 && turns.size()<4;i++) {
            var a=main(0,2,1709,5813,1709L+i);
            var src=new MainIslands(2400,1,(x,z)->x==0 && z==2 ? a:null);
            var walk=new Walk(new CourtNetwork(42,policy,src));
            var socket=walk.district(213,726).sockets().getFirst();
            if(!turns.add(socket.turns())) continue;
            var old=new Walk(new CourtNetwork(42,legacy,src));
            assertEquals(TRIM,old.at(relative(socket,71,socket.shoulder()+13,-33)));
            int layer=0;
            for(int y=socket.shoulder()+12;y<socket.height()-9;y+=56) {
                int z=layer++%2==0?-33:36;
                for(int x=-94;x<=94;x++) {
                    assertEquals(DECK,walk.at(relative(socket,x,y,z)));
                    for(int dy=1;dy<=2;dy++) assertEquals(AIR,walk.at(relative(socket,x,y+dy,z)));
                }
            }
        }
        assertEquals(4,turns.size());
    }

    @Test void expandedAbyssAcrossSeams() {
        var old=originalAbyssPolicy();
        var policy=abyssPolicy(old);
        var turns=new HashSet<Integer>();
        for(int i=0;i<32 && turns.size()<4;i++) {
            var a=main(0,2,1709,5813,1709L+i);
            var src=new MainIslands(2400,1,(x,z)->x==0 && z==2 ? a:null);
            var walk=new Walk(new CourtNetwork(42,policy,src));
            var socket=walk.district(213,726).sockets().getFirst();
            assertEquals(449,socket.height());
            if(!turns.add(socket.turns())) continue;
            for(int edge:new int[]{-96,96}) {
                assertEquals(WALL,walk.at(relative(socket,edge,250,0)));
                assertEquals(WALL,walk.at(relative(socket,0,250,edge)));
            }
            for(int x=-95;x<=95;x++) {
                assertEquals(SKY,walk.at(relative(socket,x,447,0)));
                assertEquals(WALL,walk.at(relative(socket,x,448,0)));
            }
            int throat=socket.radius()+20;
            for(int y=socket.shoulder()-3;y<=socket.shoulder()+2;y++)
                assertEquals(AIR,walk.at(relative(socket,0,y,throat)));
            int deck=socket.shoulder()+12;
            for(int x=-90;x<=90;x++) {
                assertEquals(DECK,walk.at(relative(socket,x,deck,-34)));
                assertEquals(RAIL_NORTH.rotated(socket.turns()),walk.at(relative(socket,x,deck+1,-34)));
                assertEquals(RAIL_SOUTH.rotated(socket.turns()),walk.at(relative(socket,x,deck+1,-32)));
            }
            assertEquals(153,new CourtNetwork(42,old,src).plan(0,2).sockets().getFirst().height());
            var other=main(1,2,1709+8*180,5813,56);
            var busy=new MainIslands(2400,1,(x,z)->z!=2?null:x==0?a:x==1?other:null);
            assertEquals(153,new CourtNetwork(42,policy,busy).plan(0,2).sockets().getFirst().height());
        }
        assertEquals(4,turns.size());
    }

    @Test void backedRoomsAndInspectionWalks() {
        var settings=new Dressing(100,100,42,2048,8,16,Optional.of(
                new RoomProgram(100,50,60,100,100,100,3,100,5,occupied().program().orElseThrow().rooms(),Optional.of(768))));
        var policy=interiors(shaped(new CourtShape(17,2,3,30,3,3,2,1,1,2,336,0,Optional.of(settings))));
        var a=main(-1,0,-1,32,0);
        var source=new MainIslands(2400,1,(x,z)->x==-1 && z==0 ? a : null);
        int mirrors=0,forges=0,covers=0,lamps=0,beds=0,bags=0;
        var seen=new HashSet<Integer>();
        for(int seed=0;seed<32;seed++) {
            var walk=new Walk(new CourtNetwork(seed,policy,source));
            var socket=walk.district(-1,4).sockets().getFirst();
            seen.add(socket.turns());
            for(int dx=-1;dx<=0;dx++) for(int dz=-1;dz<=0;dz++) {
                var plan=walk.district(dx,dz).structure();
                for(var volume:plan.volumes()) {
                    var m=volume.material();
                    if(volume.id().startsWith("screen_")) assertEquals(GLASS,m);
                    boolean lamp=m.name().startsWith("CAGE_") || m.name().startsWith("BLUE_");
                    if(!lamp && !m.bedding() && m!=LINEN && m!=BLANKET) continue;
                    var b=volume.box();
                    for(int x=b.minX();x<b.maxX();x++) for(int y=b.minY();y<b.maxY();y++)
                    for(int z=b.minZ();z<b.maxZ();z++) {
                        if(plan.materialAt(x,y,z)!=m) continue;
                        var at=new At(256*dx+x,y,256*dz+z);
                        if(m.bedding()) {
                            boolean head=m.name().contains("_HEAD_");
                            var other=PrisonSpatialPlan.Material.valueOf(head?m.name().replace("_HEAD_","_FOOT_"):
                                    m.name().replace("_FOOT_","_HEAD_"));
                            int step=head?-1:1;
                            int sx=new int[]{0,1,0,-1}[m.facing()],sz=new int[]{-1,0,1,0}[m.facing()];
                            assertEquals(other,walk.at(at.step(step*sx,0,step*sz)),m+" at "+at);
                            assertEquals(AIR,walk.at(at.step(0,1,0)),m+" clearance "+at);
                            assertTrue(walk.at(at.step(0,-1,0)).solid(),m+" support "+at);
                            if(head) {
                                if(m.name().startsWith("BAG_")) bags++;
                                else beds++;
                            }
                        } else if(lamp) {
                            int facing=m.facing();
                            int sx=new int[]{0,1,0,-1}[facing],sz=new int[]{-1,0,1,0}[facing];
                            var support=walk.at(at.step(-sx,0,-sz));
                            assertTrue(support==WALL || support==CELL_BRICK,"Lamp backing "+at+" "+support+" "+m);
                            lamps++;
                        } else {
                            var support=walk.at(at.step(0,-1,0));
                            assertTrue(support==COT || support==QUARTZ,"Bedding support "+at+" "+support);
                            covers++;
                        }
                    }
                }
            }
            for(var room:socket.program(seed,ROOMS)) {
                if(room.family()==CourtRooms.Family.RESTROOM) {
                    for(int i=3;i<=8;i++) for(int h=2;h<=3;h++) {
                        assertEquals(MIRROR_NORTH.rotated(socket.turns()),walk.at(inside(socket,room,i,h,4)));
                        assertEquals(WALL,walk.at(inside(socket,room,i,h,5)));
                        assertEquals(AIR,walk.at(inside(socket,room,i,h,3)));
                    }
                    mirrors++;
                }
                if(room.family()==CourtRooms.Family.FORGE) {
                    for(int h=10;h<=17;h++) {
                        assertEquals(IRON,walk.at(inside(socket,room,5,h,-10)));
                        assertEquals(WALL,walk.at(inside(socket,room,5,h,-11)));
                    }
                    assertEquals(DECK,walk.at(inside(socket,room,5,12,-9)));
                    assertEquals(AIR,walk.at(inside(socket,room,5,13,-9)));
                    forges++;
                }
            }
        }
        assertEquals(4,seen.size());
        assertTrue(mirrors>0 && forges>0 && covers>0 && lamps>0);
        System.out.println("C13 mirrors "+mirrors+", forges "+forges+", covers "+covers+", lamps "+lamps+", beds "+beds+", bags "+bags);
        assertTrue(beds>0 && bags>0);
        checkFaces(settings,true);
    }

    @Test void provisionWorkFacesAndLids() {
        checkFaces(originalAbyssPolicy().shape().orElseThrow().dressing().orElseThrow(),true,true);
    }

    private void checkFaces(Dressing options,boolean backed) {
        checkFaces(options,backed,false);
    }

    private void checkFaces(Dressing options,boolean backed,boolean provisions) {
        var a=main(-1,0,-1,32,0);
        var source=new MainIslands(2400,1,(x,z)->x==-1 && z==0 ? a : null);
        var failures=new TreeMap<String,String>();
        var turns=new HashSet<Integer>();
        int tested=0,secrets=0,hatches=0;
        for (var shape:List.of(layered(options),new CourtShape(17,2,3,30,3,3,2,1,1,2,336,0,Optional.of(options)),
                new CourtShape(24,4,4,12,4,7,4,2,0,0,372,27,Optional.of(options))))
        for (int seed=0;seed<12;seed++) {
            var policy=backed?interiors(shaped(shape)):shaped(shape);
            if(provisions) {
                var json=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,policy).getOrThrow().getAsJsonObject();
                json.addProperty("version",17);
                policy=CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();
            }
            var walk=new Walk(new CourtNetwork(seed,policy,source)) {
                @Override boolean clear(At p) {
                    return super.clear(p) && at(p.step(0,1,0))!=EXIT && switch(at(p)) {
                        case FITTING,BARS,CROSS_BARS,BENCH,TRIM,TROUGH,SKY -> false;
                        default -> true;
                    };
                }
            };
            var socket=walk.district(-1,4).sockets().getFirst();
            turns.add(socket.turns());
            var reached=walk.distances(relative(socket,0,0,2),-150,150,-150,150);
            var program=socket.program(seed,ROOMS);
            var closed=new HashSet<At>();
            for (var room:program) {
                if(shape.program()!=null) {
                    var state=shape.program().resolve(seed^socket.main().key().seed(),room);
                    int end=room.family().depth-1;
                    if(!state.attachment().isEmpty() && room.family()!=CourtRooms.Family.MAINTENANCE &&
                            !reached.containsKey(inside(socket,room,end+1,0,0))) {
                        failures.putIfAbsent("annex "+room.family(),seed+" "+state+" "+
                                java.util.stream.IntStream.range(end-6,end+2).mapToObj(u->walk.at(inside(socket,room,u,1,0))).toList());
                    }
                }
                if (room.family()==CourtRooms.Family.MAINTENANCE) {
                    int panel=room.family().depth-6;
                    var approach=inside(socket,room,panel-1,0,0);
                    assertTrue(reached.containsKey(approach));
                    assertEquals(PANEL,walk.at(inside(socket,room,panel,1,0)));
                    assertEquals(PANEL,walk.at(inside(socket,room,panel,2,0)));
                    var cache=inside(socket,room,panel+3,0,0);
                    assertEquals(FITTING,walk.at(cache.step(0,1,0)));
                    closed.add(cache);
                    if(shape.program()!=null) closed.add(inside(socket,room,room.family().depth+5,0,-3));
                    // Walking through the opened two-high panel and back needs only two clear body cells.
                    for (int at=panel-1;at<=panel+2;at++) {
                        var floor=inside(socket,room,at,0,0);
                        assertTrue(walk.at(floor).solid());
                        for (int y=1;y<=2;y++) assertEquals(at==panel ? PANEL : AIR,walk.at(floor.step(0,y,0)));
                    }
                    secrets++;
                }
                if (room.family()==CourtRooms.Family.KITCHEN) {
                    assertEquals(FITTING,walk.at(inside(socket,room,7,1,room.family().width/2-1)));
                    if (!program.contains(new CourtRooms.Room(CourtRooms.Family.MESS,room.side(),room.floor(),room.center()+21))) {
                        assertEquals(WALL,walk.at(inside(socket,room,10,2,7)));
                        continue;
                    }
                    assertTrue(reached.containsKey(inside(socket,room,10,0,5)));
                    assertTrue(reached.containsKey(inside(socket,room,10,0,11)));
                    for (int z=7;z<=9;z++) {
                        assertEquals(QUARTZ,walk.at(inside(socket,room,10,1,z)));
                        for (int y=2;y<=3;y++) assertEquals(AIR,walk.at(inside(socket,room,10,y,z)));
                    }
                    hatches++;
                }
            }
            for (int x=-1;x<=0;x++) for (int z=-1;z<=0;z++) {
                var d=walk.district(x*256,z*256);
                for (var e:d.structure().fittings().entrySet()) {
                    var p=e.getKey();
                    var at=new At(x*256+p.x(),p.y()-1,z*256+p.z());
                    var fit=e.getValue();
                    var role=fit.fixture();
                    if(fit.chest() || fit.shulker()) assertEquals(AIR,walk.at(at.step(0,2,0)));
                    assertTrue(walk.at(at).solid(),at::toString);
                    boolean plumbing=role==PrisonSpatialPlan.Fixture.TOILET || provisions &&
                            (role==PrisonSpatialPlan.Fixture.SINK || role==PrisonSpatialPlan.Fixture.BASIN);
                    int face=fit.facing()^(plumbing?2:0);
                    // Countertop equipment is reached from the adjacent working floor.
                    int rise=switch(role) {case WOK,OIL -> 1; case RACK -> 2; default -> 0;};
                    boolean front=false,any=false;
                    for (int i=0;i<4;i++) {
                        var near=at.step(new int[]{0,1,0,-1}[i],-rise,new int[]{-1,0,1,0}[i]);
                        if (reached.containsKey(near)) {any=true;if(i==face) front=true;}
                    }
                    boolean sided=switch(role) {
                        case SINK,STOVE,TOILET,DESK,BASIN,FURNACE,LOOM,WOK,RACK,OIL -> true;
                        default -> false;
                    };
                    if (closed.contains(at)) {
                        assertEquals(PrisonSpatialPlan.Fixture.SERVICE,role);
                        assertFalse(any);
                    } else if (!any || sided && !front) {
                        String where=CourtInspection.describe(d,seed,ROOMS,at.x,at.y+33,at.z);
                        failures.putIfAbsent(role+" "+where.split("\n")[0],seed+" "+at+" "+fit);
                    }
                    tested++;
                }
            }
        }
        assertTrue(hatches>0 && secrets>0);
        System.out.println("Work faces checked "+tested+" failures "+failures);
        assertEquals(4,turns.size());
        assertTrue(failures.isEmpty(),failures::toString);
    }

    @Test void dressingControlsAreStrictAndDoNotRerollOtherLayers() {
        var a=main(0,0,1024,1024,7);
        var source=new MainIslands(2400,1,(x,z)->x==0 && z==0 ? a : null);
        var policy=shaped(layered(FULL));
        var json=CourtPolicy.CODEC.encodeStart(JsonOps.INSTANCE,policy).getOrThrow().getAsJsonObject();
        var before=GenerationFingerprint.of(42,json,"native");
        var data=json.getAsJsonObject("shape").getAsJsonObject("dressing");
        for (String k:List.copyOf(data.keySet())) {
            var old=data.remove(k);
            assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).isError());
            data.addProperty(k,-1);
            assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).isError());
            data.add(k,old);
        }
        data.addProperty("variant",43);
        assertNotEquals(before,GenerationFingerprint.of(42,json,"native"));
        json.addProperty("version",9);
        assertTrue(CourtPolicy.CODEC.parse(JsonOps.INSTANCE,json).isError());

        var all=new CourtNetwork(42,policy,source).plan(0,0);
        var quiet=new CourtNetwork(42,shaped(layered(new Dressing(100,100,42,0,8,0))),source).plan(0,0);
        var plain=new CourtNetwork(42,shaped(layered(new Dressing(100,100,42,2048,0,16))),source).plan(0,0);
        assertEquals(all.structure().fittings(),quiet.structure().fittings());
        assertEquals(0,quiet.layers().getFirst().detailBlocks());
        assertTrue(quiet.layers().getFirst().shedDetails()>0);
        assertEquals(0,plain.layers().getFirst().extraTables());
        assertTrue(plain.layers().getFirst().shedTables()>0);
        assertEquals(all.structure().volumes().stream().filter(v->v.id().startsWith("detail/")).map(v->List.of(v.box(),v.material())).toList(),
                plain.structure().volumes().stream().filter(v->v.id().startsWith("detail/")).map(v->List.of(v.box(),v.material())).toList());
        var l=all.layers().getFirst();
        assertEquals(all.structure().fittings().size(),l.fittings());
        assertEquals(l.processors(),all.structure().fittings().values().stream()
                .filter(f->f.fixture()==PrisonSpatialPlan.Fixture.STOVE || f.fixture()==PrisonSpatialPlan.Fixture.FURNACE).count());
        assertTrue(l.processors()>=2);
        var pieces=PrisonPieces.describe(all,42,policy,32,0,0);
        var overlay=PrisonDetails.describe(all,pieces,32,0,0);
        assertEquals(all.layers(),overlay.budgets());
        assertEquals(l.fittings(),overlay.items().stream().filter(i->i.kind().equals("fitting")).count());
        assertEquals(l.detailBoxes(),overlay.items().stream().filter(i->i.kind().equals("detail")).count());
        var ids=new HashSet<String>();
        for (var item:overlay.items()) {
            assertTrue(ids.add(item.id()));
            assertTrue(pieces.stream().anyMatch(p->p.id().equals(item.parentId())),item::toString);
            if (item.kind().equals("fitting")) {
                var b=item.bounds();
                var f=all.structure().fittings().get(new PrisonSpatialPlan.Point(b.minX(),b.minY()-32,b.minZ()));
                assertEquals(f.facing(),item.facing());
                assertEquals(f.fixture().name().toLowerCase(Locale.ROOT),item.role());
            }
        }
    }
}
