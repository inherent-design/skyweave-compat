package design.inherent.skyweaveprison.world;

import java.util.*;
import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.*;
import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.Material.*;
import static design.inherent.skyweaveprison.world.CourtRooms.Family.*;

/** Occupied bands attached to the two court crossings. All placement decisions precede clipping. */
final class CourtRooms {
    enum Family {
        DOUBLE(23,19,41), GALLERY(33,25,41), SPLIT(25,25,33), RADIAL(41,25,41),
        DORM(25,13,33), ISOLATION(17,19,33),
        CHECKPOINT(9,13,11), GUARD(11,9,15), ADMIN(15,13,21), KITCHEN(15,9,21), MESS(25,19,33),
        RESTROOM(9,7,13), SHOWERS(13,9,17), JANITOR(7,7,9), MAINTENANCE(15,13,21),
        LAUNDRY(17,13,21), INTAKE(17,13,25), INFIRMARY(17,13,25), VISITATION(17,13,25),
        FORGE(21,19,29), CLOTH(21,13,25), WORKSHOP(21,13,25), ARCHIVE(15,19,25),
        LIBRARY(21,19,29), CHAPEL(17,25,29), EXECUTION(15,13,21);

        final int width,height,depth;
        Family(int width,int height,int depth) { this.width=width; this.height=height; this.depth=depth; }
    }

    record Room(Family family,int side,int floor,int center) {}
    private final RoomPolicy policy;
    private final SplittableRandom random;
    private final CourtNetwork.Builder output;
    private final int radius;
    private final Optional<RoutePolicy> routes;
    private final long seed;
    private int side, x, y, z, cells, caches, cellCaches, fittings, processing, primitives;

    CourtRooms(RoomPolicy policy,long seed,int radius,CourtNetwork.Builder output,Optional<RoutePolicy> routes) {
        this.routes=routes;
        this.seed=seed;
        this.policy=policy;
        this.random=roomRandom(seed);
        this.output=output;
        this.radius=radius;
    }

    static SplittableRandom roomRandom(long seed) {
        return new SplittableRandom(seed^0x47b3d10d7630ee4aL);
    }

    static List<Room> program(RoomPolicy p, SplittableRandom rng) {
        int roll=rng.nextInt(100);
        var styles=roll<p.communal() ? List.of(DORM,GALLERY,SPLIT)
                : roll<p.communal()+p.controlled() ? List.of(DOUBLE,GALLERY,SPLIT,RADIAL)
                : List.of(ISOLATION,DOUBLE,RADIAL,SPLIT);
        var extras=new ArrayList<>(styles.subList(1,styles.size()));
        var rooms=new ArrayList<>(List.of(
                new Room(styles.getFirst(),-1,6,0),new Room(extras.remove(rng.nextInt(extras.size())),1,6,0),
                new Room(GUARD,-1,6,-31),new Room(CHECKPOINT,-1,6,-43),
                new Room(RESTROOM,1,6,-28),new Room(SHOWERS,1,6,-41),
                new Room(MESS,-1,36,-10),new Room(KITCHEN,-1,36,11),new Room(JANITOR,-1,36,-30),
                new Room(MAINTENANCE,1,36,-35),new Room(LAUNDRY,1,36,-15),new Room(ADMIN,-1,66,-33)));
        var choices=new ArrayList<>(List.of(INTAKE,INFIRMARY,VISITATION,FORGE,CLOTH,WORKSHOP,ARCHIVE,LIBRARY,CHAPEL));
        var third=rng.nextInt(100)<p.thirdWing() ? extras.get(rng.nextInt(extras.size())) : choices.remove(rng.nextInt(choices.size()));
        rooms.add(new Room(third,-1,66,0));
        rooms.add(new Room(choices.remove(rng.nextInt(choices.size())),1,36,8));
        for (int center : new int[]{-36,-11,14}) {
            var family=center==-36 && rng.nextInt(100)<p.execution() ? EXECUTION : choices.remove(rng.nextInt(choices.size()));
            rooms.add(new Room(family,1,66,center));
        }
        return List.copyOf(rooms);
    }

    void build(int version,int nodeRise) {
        var rooms=program(policy,random);
        if (rooms.size()>48) throw new IllegalStateException("Room limit exceeded");
        for (int sign:new int[]{-1,1}) {
            side=sign; x=radius; y=z=0;
            circulation();
        }
        for (var room:rooms) {
            site=room; side=room.side; x=radius+12; y=room.floor; z=room.center;
            new RoomInterior(this,room.family,version).build();
        }
        // Shared serving window between the two food rooms. The sill stays solid.
        side=-1; x=radius+12; y=36; z=3;
        int start=version>=4 ? 10 : 5;
        if (version>=4) {
            // Beyond the stairs. Close both ends and the top of the
            // one-block gap between shells even if a player climbs the sill.
            box("hatch",9,0,0,18,4,0,MASONRY,75);
            for (int u:new int[]{9,18}) box("jamb",u,1,-1,u,4,1,WOOD,76);
            box("lintel",10,4,-1,17,4,1,QUARTZ,76);
            for (int u:new int[]{11,16}) box("counter_light",u,4,0,u,4,0,LIGHT,77);
        }
        box("serving",start,1,-1,start+7,1,1,QUARTZ,80);
        box("opening",start,2,-1,start+7,3,1,AIR,81);
        routes.ifPresent(policy -> new WingRoutes(this,radius).build(rooms,policy,seed,nodeRise));
    }

    private boolean shaped;
    private int revision;
    boolean backed() { return revision>=13; }
    private RoomProgram program;
    private Room site;
    private RoomProgram.State state;

    private String extension;
    int layout() { return state==null ? 0 : state.layout(); }
    boolean maintained() { return state!=null && state.condition().equals("staffed"); }
    void prop(int u,int v,Fixture role,int rise) {
        fit(u,v,role,0,rise);
    }
    boolean abandoned() { return state!=null && state.condition().equals("abandoned"); }

    CourtNetwork.Summary buildShaped(CourtShape shape,CourtNetwork.Socket socket,int requestedHeight,int revision) {
        this.revision=revision;
        shaped=true;
        var layout=new ShapedRooms(shape,radius);
        var rooms=layout.program(policy,random);
        int links=Math.min(shape.levels(),shape.crosslinks());
        boolean upper=new SplittableRandom(seed^0x45cda41e728b9b1eL).nextInt(100)<routes.orElseThrow().upperCrossing();
        layout.build(this,radius,output,links,shape.serviceRoutes(),socket.annexes(),upper,seed);
        program=shape.program();

        boolean dressed=shape.dressing().isPresent();
        for (var room:rooms) {
            locate(room,shape);
            if(program!=null) state=program.resolve(seed,room);
            new RoomInterior(this,room.family,revision).build();
            if (dressed && room.family==KITCHEN && rooms.contains(new Room(MESS,side,y,z+21))) {
                box("hatch/sill",9,1,7,12,1,9,QUARTZ,87);
                box("hatch/open",9,2,7,12,3,9,AIR,87);
                box("hatch/lintel",9,4,7,12,4,9,TRIM,87);
                for (int at:new int[]{8,13}) box("hatch/jamb",at,1,7,at,4,9,TRIM,87);
            }
        }
        if (dressed) {
            if(program!=null) for(var room:rooms) {
                locate(room,shape);
                state=program.resolve(seed,room);
                extension=state.attachment();
                RoomAnnex.build(this,room,state);
                extension=null;
            }
            var layers=new RoomLayers(shape.dressing().orElseThrow(),seed);
            for (var room:rooms) {
                locate(room,shape);
                layers.furnish(this,room,socket);
            }
            if (output.near(socket.main().blockX(),socket.main().blockZ(),0))
                output.layers.add(layers.report(socket,fittings,processing,caches,cells));
        }
        return new CourtNetwork.Summary(socket.main().blockX(),socket.main().blockZ(),requestedHeight,
                socket.height(),rooms.size(),(int)rooms.stream().filter(r->WingRoutes.housing(r.family)).count(),
                (int)rooms.stream().map(Room::floor).distinct().count(),links,shape.serviceRoutes(),socket.annexes());
    }

    private void locate(Room room,CourtShape shape) {
        site=room; side=room.side; x=radius+shape.door(); y=room.floor; z=room.center;
    }

    boolean spareFitting() { return fittings<64; }

    void extraTable(int u,int v,long roll) {
        if (++fittings>64) throw new IllegalStateException("Prison fitting budget exceeded");
        output.fit(side*(x+u),y+1,z+v,Fixture.TABLE,2,roll,"extra/table");
    }

    boolean connected() { return routes.isPresent(); }

    void wing(int sign) {
        side=sign;
        x=radius; y=z=0;
    }

    /** The second exit from each side is six blocks higher. The tall flights start
     * behind the turn, with a three-block landing between ten-step sections. */
    private void circulation() {
        for (int base:new int[]{6,36,66}) {
            corridor(10,base,-46,10,base==6 ? 20 : 26);
            if (base>6) corridor(4,base,-46,10,-46);
            if (base<66) {
                corridor(4,base,-7,4,-4);
                corridor(4,base,-4,10,-4);
                for (int section=0;section<3;section++) {
                    int start=-9-section*13, floor=base+section*10;
                    for (int i=0;i<10;i++) step(floor+i+1,start-i,STAIR_NORTH);
                    if (section<2) corridor(4,floor+10,start-12,4,start-10);
                }
            }
        }
        corridor(-2,6,-4,4,-4);
        corridor(-2,12,5,4,5);
        for (int i=0;i<6;i++) step(7+i,-2+i,STAIR_SOUTH);
    }

    void corridor(int a,int floor,int from,int b,int to) {
        box("service",a < -2 ? a : Math.max(-2,a-2),floor,from-2,b+2,floor+4,to+2,WALL,50);
        box("walk",a-1,floor,from-1,b+1,floor,to+1,FLOOR,52);
        box("passage",a-1,floor+1,from-1,b+1,floor+3,to+1,AIR,54);
        if (a==b) for (int i=from;i<=to;i+=9) box("lamp",a,floor,i,a,floor,i,LIGHT,53);
    }

    void step(int floor,int at,Material stair) {
        box("stairwell",2,floor-1,at,6,floor+4,at,WALL,56);
        box("step",3,floor,at,5,floor,at,stair,57);
        box("headroom",3,floor+1,at,5,floor+3,at,AIR,58);
        if (floor%5==0) box("lamp",2,floor+1,at,2,floor+1,at,LIGHT,59);
    }

    // All interior dimensions are local, with +X leading away from the court.
    void box(String name,int a,int b,int c,int d,int e,int f,Material m,int priority) {
        if (++primitives>(shaped ? 6000 : 3500)) throw new IllegalStateException("Wing primitive limit exceeded");
        if (side<0) {
            if (m.facing()==1 || m.facing()==3) m=m.rotated(2);
            if (m==STAIR_EAST) m=STAIR_WEST;
            else if (m==STAIR_WEST) m=STAIR_EAST;
        }
        output.box(name,side>0 ? x+a : -x-d,y+b,z+c,side>0 ? x+d : -x-a,y+e,z+f,m,priority);
    }

    void fit(int u,int v,Fixture role,int facing) {
        fit(u,v,role,facing,0);
    }
    private void fit(int u,int v,Fixture role,int facing,int rise) {
        if (++fittings>64 || role.cache() && ++caches>16 ||
                (role==Fixture.STOVE || role==Fixture.FURNACE) && ++processing>16)
            throw new IllegalStateException("Prison fitting budget exceeded");
        long roll=random.nextLong()|1L;
        if(program==null || !role.cache()) {
            output.fit(side*(x+u),y+1+rise,z+v,role,side>0 ? facing : -facing,roll);
            return;
        }
        String name=extension==null ? RoomProgram.id(site.family) : extension;
        long key=RoomProgram.address(seed,site)^((long)u<<32)^((long)rise<<16)^(v+64L);
        boolean tiered=revision>=16;
        boolean hidden=extension==null && site.family==MAINTENANCE;
        int tier=tiered ? program.stock(name,state.condition(),key,hidden) : program.tier(name,state.condition(),key);
        String pool=tier==0?"scrap":program.rooms().get(name).pool();
        boolean chest=(!tiered || tier!=2) && extension==null && switch(site.family) {
            case ADMIN,GUARD,INFIRMARY,FORGE,WORKSHOP -> true;
            default -> false;
        };
        if(revision>=17) {
            // Secure desks and records get chests. Small domestic finds use pots.
            boolean desk=extension==null && switch(site.family) {
                case GUARD,ADMIN,ARCHIVE,FORGE,WORKSHOP,INFIRMARY -> true;
                default -> false;
            };
            chest=switch(tier) {
                case 0 -> desk;
                case 1 -> desk && !pool.equals("food") && !pool.equals("medical") || pool.equals("records");
                case 2 -> desk || pool.equals("records") || pool.equals("personal");
                case 3 -> false;
                default -> throw new IllegalStateException("Unknown cache tier");
            };
        }
        if(chest || revision>=17 && tier==3) box("lid",u,2+rise,v,u,2+rise,v,AIR,94);
        output.fit(side*(x+u),y+1+rise,z+v,role,side>0 ? facing : -facing,roll,
                "fixture", (revision>=17 ? "provisions/" : tiered ? "reserves/" : "stores/")+pool+"_"+tier,chest);
    }
    void supply(int u,int v) {
        if(!extension.equals("lift") && fittings<64 && caches<16 && program.rooms().get(extension).score()>0)
            fit(u,v,Fixture.SERVICE,3);

    }
    void reserveBay() {
        if (++cells>96) throw new IllegalStateException("Prison cell budget exceeded");
    }
    void bay(int u,int v,int rise) {
        reserveBay();
        if (cellCaches<4 && random.nextInt(policy.cellInterval())==0) {
            cellCaches++;
            fit(u,v,Fixture.FOOD,3,rise);
        }
    }
}
