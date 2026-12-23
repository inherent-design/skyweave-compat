package design.inherent.skyweaveprison.world;

import java.util.*;
import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.*;
import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.Material.*;

/** Regional clipping is the last operation. A chamber, route or court crossing a seam
 * is reconstructed from the same accepted anchors on both sides. */
public final class CourtNetwork {
    static final int LINK = 336;
    private static final int HALO = LINK + 4;
    private static final int BASE = 16;
    private final long seed;
    private final CourtPolicy policy;
    private final MainIslands provider;

    public record Socket(MainIslands.Main main, int turns, int radius, int height, int rise) {
        public int exitY() { return 49+rise; }

        // Exact operator entry keeps the marker inside the arrival ticket.
        // Regional entry retains its original east landing for saved fixtures.
        public int approachX() { return main.blockX()+((main.blockX()&15)<14 ? 2 : -2); }
        public boolean matches(int x,int y,int z) {
            return x==main.blockX() && y==exitY() && z==main.blockZ();
        }
    }
    /** Ground passage center in Prison blocks, shared by both clipped regions.
     * The lower gallery is on the right (+1) or left (-1) facing east or south. */
    public record Crossing(int x,int z,boolean alongX,int lowerSide) {}

    public record District(PrisonSpatialPlan structure, List<Socket> sockets, List<Crossing> crossings) {
        public District {
            sockets = List.copyOf(sockets);
            crossings = List.copyOf(crossings);
        }

        public District(PrisonSpatialPlan structure,List<Socket> sockets) {
            this(structure,sockets,List.of());
        }

        public Socket socketAt(int x,int y,int z) {
            Socket match=null;
            for (var socket:sockets) if (socket.matches(x,y,z)) {
                if (match!=null) throw new IllegalStateException("Ambiguous Prison exit");
                match=socket;
            }
            return match;
        }
    }

    public CourtNetwork(long seed, CourtPolicy policy, MainIslands provider) {
        this.seed = seed;
        this.policy = Objects.requireNonNull(policy);
        this.provider = provider;
    }

    public District plan(int regionX, int regionZ) {
        int x = Math.multiplyExact(regionX,256), z = Math.multiplyExact(regionZ,256);
        if (Math.abs((long)x) > 30_000_256 || Math.abs((long)z) > 30_000_256)
            throw new IllegalArgumentException("Outside Prison domain");
        var output = new Builder(x,z,policy.lampInterval());
        var sockets = new ArrayList<Socket>();
        var anchors = neighborhood(x,z);
        if (policy.routes().isPresent()) {
            new DistrictRoutes(seed,policy.routes().orElseThrow(),output,anchors).build();
        } else {
            output.route(x-3,z+128,x+258,z+128);
            output.route(x+128,z-3,x+128,z+258);
        }
        for (int i=0; i<anchors.size(); i++) {
            var a = anchors.get(i);
            int ax = a.blockX(), az = a.blockZ();
            if (policy.routes().isEmpty()) {
                if (output.near(ax,az,132)) {
                    int hub = Math.floorDiv(ax,256)*256+128;
                    output.route(ax,az,hub,az);
                }
                // A direct Manhattan journey between neighbors avoids the detour via two hubs.
                for (int j=i+1; j<anchors.size(); j++) {
                    var b = anchors.get(j);
                    if (Math.hypot(a.projectedX()-b.projectedX(),a.projectedZ()-b.projectedZ()) > LINK) continue;
                    output.route(ax,az,b.blockX(),az);
                    output.route(b.blockX(),az,b.blockX(),b.blockZ());
                }
            }
            if (!output.near(ax,az,90)) continue;
            var socket = fit(a,anchors);
            if (output.near(ax,az,0)) sockets.add(socket);
            output.complex(socket);
            policy.rooms().ifPresent(rooms -> {
                var wings=new CourtRooms(rooms,seed ^ a.key().seed(),socket.radius(),output,policy.routes());
                wings.build(policy.version(),socket.rise());
            });
        }
        return new District(output.build(policy.rooms().isPresent()),sockets,output.crossings);
    }

    private List<MainIslands.Main> neighborhood(int x, int z) {
        if (provider == null) return List.of();
        int halo=HALO+(policy.routes().isPresent()?32:0);
        int x0 = Math.max(-30_000_000,(x-halo)*8), z0 = Math.max(-30_000_000,(z-halo)*8);
        int x1 = Math.min(29_999_999,(x+256+halo)*8-1), z1 = Math.min(29_999_999,(z+256+halo)*8-1);
        if (x0>x1 || z0>z1) return List.of();
        var cursor = provider.query(x0,z0,x1,z1);
        var list = new ArrayList<MainIslands.Main>();
        while (!cursor.done()) for (var a : cursor.read(32)) {
            if (a.x()<x0 || a.z()<z0 || a.x()>x1 || a.z()>z1) continue;
            if (list.size()==96) throw new IllegalStateException("Unsupported projected island density");
            list.add(a);
        }
        list.sort(Comparator.comparingInt((MainIslands.Main a)->a.key().cellX()).thenComparingInt(a->a.key().cellZ()));
        return list;
    }

    private Socket fit(MainIslands.Main a, List<MainIslands.Main> anchors) {
        var random = new SplittableRandom(seed ^ a.key().seed());
        int roll = random.nextInt(100), first = random.nextInt(4);
        int height = roll < policy.reference() ? 27 : roll >= 100-policy.monumental() ? 129 :
                random.nextBoolean() ? 65 : 97;
        int radius = height == 129 ? 32 : height == 97 ? 24 : 16;
        // A convex nearest-anchor cell contains the whole reservation iff it contains all corners.
        // At most eight attempts, independent of the order in which chunks arrive.
        for (int r : new int[]{radius,16}) for (int n=0; n<4; n++) {
            int turns = (first+n)%4;
            if (reserved(a,anchors,r,turns,policy.rooms().isPresent()))
                return new Socket(a,turns,r,r == radius ? height : 65,
                        policy.nodeLevels().map(levels->NodeStairs.rise(seed,levels,a,anchors)).orElse(0));
        }
        throw new IllegalStateException("Cannot reserve court and chamber for "+a.key());
    }

    private static boolean reserved(MainIslands.Main a, List<MainIslands.Main> anchors, int r, int turns, boolean furnished) {
        int half=furnished ? r+53 : r+1;
        int min=furnished ? Math.min(-7,20+r-51) : -7;
        int max=furnished ? 20+r+Math.max(31,r+1) : 21+2*r;
        for (int dx : new int[]{-half,half}) for (int dz : new int[]{min,max}) {
            int x=dx, z=dz;
            for (int i=0;i<turns;i++) { int t=x; x=-z; z=t; }
            double px=a.blockX()+x, pz=a.blockZ()+z;
            double own=Math.hypot(px-a.projectedX(),pz-a.projectedZ());
            for (var other : anchors) if (other != a &&
                    Math.hypot(px-other.projectedX(),pz-other.projectedZ()) <= own) return false;
        }
        return true;
    }

    static final class Builder {
        final List<Crossing> crossings=new ArrayList<>(4);
        final Map<Point,Fitting> fittings=new HashMap<>();
        final int x, z, interval;
        final List<Volume> volumes = new ArrayList<>();
        int ox, oz, turns;
        Builder(int x,int z,int interval) { this.x=x; this.z=z; this.interval=interval; }

        boolean near(int px,int pz,int margin) {
            return px>=x-margin && px<x+256+margin && pz>=z-margin && pz<z+256+margin;
        }

        // Inclusive construction coordinates relative to the chamber and floor.
        void box(String id, int x0,int y0,int z0,int x1,int y1,int z1,Material m,int priority) {
            for (int i=0;i<turns;i++) {
                int lo=-z1, hi=-z0; z0=x0; z1=x1; x0=lo; x1=hi;
            }
            x0=Math.max(0,x0+ox-x); x1=Math.min(255,x1+ox-x);
            z0=Math.max(0,z0+oz-z); z1=Math.min(255,z1+oz-z);
            if (x0>x1 || z0>z1) return;
            volumes.add(new Volume(id+"_"+volumes.size(),new Box(x0,BASE+y0,z0,x1+1,BASE+y1+1,z1+1),
                    m.rotated(turns),priority));
        }

        void fit(int x0,int y0,int z0,Fixture type,int facing,long seed) {
            int before=volumes.size();
            box("fixture",x0,y0,z0,x0,y0,z0,FITTING,95);
            if (before==volumes.size()) return;
            var box=volumes.getLast().box();
            var point=new Point(box.minX(),box.minY(),box.minZ());
            if (fittings.putIfAbsent(point,new Fitting(type,(facing+turns)&3,seed))!=null)
                throw new IllegalArgumentException("Duplicate Prison fitting "+point);
        }

        void route(int ax,int az,int bx,int bz) {
            ox=oz=turns=0;
            int l=Math.min(ax,bx), h=Math.max(ax,bx), n=Math.min(az,bz), s=Math.max(az,bz);
            if (l>x+257 || h<x-2 || n>z+257 || s<z-2) return;
            box("route",l-2,0,n-2,h+2,4,s+2,WALL,10);
            box("tread",l-1,0,n-1,h+1,0,s+1,FLOOR,30);
            box("clear",l-1,1,n-1,h+1,3,s+1,AIR,30);
            // The phase is global, including on the extensions across district edges.
            for (int i=Math.ceilDiv(l,interval)*interval;i<=h;i+=interval)
                box("guide",i,0,n,i,0,n,LIGHT,35);
            for (int i=Math.ceilDiv(n,interval)*interval;i<=s;i+=interval)
                box("guide",l,0,i,l,0,i,LIGHT,35);
        }

        void complex(Socket socket) {
            ox=socket.main.blockX(); oz=socket.main.blockZ(); turns=socket.turns;
            int r=socket.radius, h=socket.height;
            box("exit",0,1+socket.rise,0,0,1+socket.rise,0,EXIT,socket.rise==0?55:95);
            if (socket.rise>0) NodeStairs.build(this,socket.rise);
            box("chamber",-5,0,-6,5,8,6,WALL,15);
            box("chamber_clear",-4,1,-5,4,7,5,AIR,20);
            box("chamber_floor",-4,0,-5,4,0,5,FLOOR,20);
            box("threshold",-2,0,6,2,4,20,WALL,15);
            box("approach",-1,1,5,1,3,21,AIR,30);
            box("approach_floor",-1,0,5,1,0,21,FLOOR,30);
            for (int i : new int[]{-3,3}) {
                box("marker",i,1,5,i,6,5,TRIM,40);
                box("beacon",i,4,5,i,4,5,LIGHT,41);
            }
            box("threshold_light",0,4,13,0,4,13,LIGHT,40);
            switch (turns) {
                case 0 -> oz+=20+r;
                case 1 -> ox-=20+r;
                case 2 -> oz-=20+r;
                case 3 -> ox+=20+r;
            }
            box("cap_and_walls",-r,0,-r,r,h-1,r,WALL,15);
            box("court",-r+1,1,-r+1,r-1,h-3,r-1,AIR,20);
            box("paving",-r+1,0,-r+1,r-1,0,r-1,FLOOR,20);
            box("night",-r+1,h-2,-r+1,r-1,h-2,r-1,SKY,25);
            for (int i=-r+4;i<r;i+=interval) {
                for (int j=-r+4;j<r;j+=interval)
                    box("floor_light",i,0,j,i,0,j,LIGHT,35);
                for (int side : new int[]{-r,r})
                    box("pilaster",side,4,i,side,h-3,i,TRIM,40);
            }
            for (int side : new int[]{-1,1}) {
                int lane=side*(r-4);
                for (int level=0;level<2;level++) {
                    int y=level*6, at=-11+level*9;
                    for (int i=0;i<6;i++) {
                        int top=y+i+1;
                        box("riser",lane-1,1,at+i,lane+1,top,at+i,DETAIL,42);
                        box("flight",lane-1,top,at+i,lane+1,top,at+i,STAIR_SOUTH,45);
                        for (int rail : new int[]{lane-2,lane+2})
                            box("parapet",rail,top-1,at+i,rail,top+1,at+i,TRIM,46);
                    }
                }
            }
            for (int level=1;level<=2;level++) {
                int y=level*6, at=-14+level*9;
                box("bridge",-r+2,y,at,r-2,y,at+2,DETAIL,42);
                box("deck",-r+7,y,at,r-7,y,at+2,DECK,45);
                for (int edge : new int[]{at-1,at+3}) {
                    int end=level==2 && edge==at+3 ? r-2 : r-6;
                    box("guard",-end,y+1,edge,end,y+2,edge,TRIM,47);
                    for (int i=-end+2;i<end;i+=interval)
                        box("sconce",i,y+1,edge,i,y+1,edge,LIGHT,48);
                }
                for (int side : new int[]{2-r,r-2})
                    box("guard",side,y+1,at,side,y+2,at+2,TRIM,47);
            }
        }

        PrisonSpatialPlan build(boolean furnished) {
            if (!furnished) return new PrisonSpatialPlan(new Box(0,0,0,256,192,256),volumes);
            return PrisonSpatialPlan.furnished(new Box(0,0,0,256,192,256),volumes,fittings);
        }
    }
}
