package design.inherent.skyweaveprison.world;

import java.util.*;
import static design.inherent.skyweaveprison.world.CourtRooms.*;
import static design.inherent.skyweaveprison.world.CourtRooms.Family.*;
import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.Material.*;

/** C9 reserves whole room envelopes before clipping. Tall shells consume slots on later floors. */
final class ShapedRooms {
    private final CourtShape shape;
    private final List<Room> rooms=new ArrayList<>();
    private final int rear;

    ShapedRooms(CourtShape shape,int radius) {
        this.shape=shape;
        rear=Math.max(32,radius+4);
    }

    private boolean fits(Room candidate) {
        for (var other:rooms) {
            if (candidate.side()!=other.side() || candidate.floor()>=other.floor()+other.family().height
                    || other.floor()>=candidate.floor()+candidate.family().height) continue;
            if (Math.abs(candidate.center()-other.center())<=candidate.family().width/2+other.family().width/2+1)
                return false;
        }
        return true;
    }

    // Reserve every functional position before clipping, including up to four personal cell caches.
    private int fittings(Family family) {
        return switch (family) {
            case ISOLATION -> 8;
            case MESS -> 9;
            case VISITATION,FORGE -> 4;
            case KITCHEN -> shape.program()!=null && shape.program().regionPitch().isPresent() ? 8 : shape.dressing().isPresent() ? 5 : 4;
            case ADMIN,MAINTENANCE,CLOTH,WORKSHOP -> 3;
            case GUARD,RESTROOM,JANITOR,LAUNDRY,ARCHIVE,LIBRARY,INFIRMARY -> 2;
            case INTAKE -> 1;
            default -> 0;
        };
    }

    List<Room> program(RoomPolicy policy,SplittableRandom rng) {
        var original=CourtRooms.program(policy,rng);
        var housing=original.stream().map(Room::family).filter(WingRoutes::housing).toList();
        var choices=new ArrayList<>(original.stream().map(Room::family).filter(f->!WingRoutes.housing(f)).toList());
        // A wing is an occupied side of a band. Reserve housing before compact infill.
        for (int i=0;i<shape.wings();i++) {
            var family=housing.get(i%housing.size());
            for (int j=i;j<2*shape.levels();j++) {
                var room=new Room(family,j%2==0 ? -1 : 1,shape.floor(j/2),0);
                if (fits(room)) {rooms.add(room);break;}
            }
        }
        // Reserve one shared serving wall where an entire band is available.
        if (shape.dressing().isPresent()) {
            for (int band=0;band<2*shape.levels();band++) {
                int side=band%2==0 ? -1 : 1, floor=shape.floor(band/2);
                var kitchen=new Room(KITCHEN,side,floor,-37);
                var mess=new Room(MESS,side,floor,-16);
                if (!fits(kitchen) || !fits(mess)) continue;
                rooms.add(kitchen);
                rooms.add(mess);
                choices.remove(KITCHEN);
                choices.remove(MESS);
                break;
            }
        }
        var program=shape.program();
        if(program!=null) {
            // A weighted shuffle retains the original specialist and execution rolls.
            choices.removeIf(f->program.rooms().get(RoomProgram.id(f)).weight()==0);
            var selection=new ArrayList<Family>();
            while(!choices.isEmpty()) selection.add(draw(choices,program,rng));
            var pool=new ArrayList<Family>();
            for(var f:Family.values())
                if(!WingRoutes.housing(f) && f!=EXECUTION && f!=KITCHEN && f!=MESS
                        && program.rooms().get(RoomProgram.id(f)).weight()>0) pool.add(f);
            for(int i=0;i<program.repeatLimit();i++) {
                var round=new ArrayList<>(pool);
                while(!round.isEmpty()) selection.add(draw(round,program,rng));
            }
            choices=selection;
        }
        // Repeated service spaces are inert. Keep the functional program within the C8 inventory budget.
        if (program==null) for (int i=0;i<shape.roomCount();i++) choices.add(i%2==0 ? CHECKPOINT : SHOWERS);
        int remaining=64-4-rooms.stream().mapToInt(r->fittings(r.family())).sum();
        int stores=12;
        for(var room:rooms) if(room.family()==KITCHEN || room.family()==MESS) stores--;
        int next=0;
        for (var family:choices) {
            if (rooms.size()>=shape.roomCount()) break;
            if (fittings(family)>remaining) continue;
            boolean stash=switch(family) {
                case GUARD,KITCHEN,MESS,JANITOR,LAUNDRY,MAINTENANCE,ADMIN,ARCHIVE,INFIRMARY,FORGE,WORKSHOP,CLOTH -> true;
                default -> false;
            };
            if(program!=null) {
                if(stash && stores<=0) continue;
                if(rooms.stream().filter(r->r.family()==family).count()>=program.repeatLimit()) continue;
                next=switch(family) {
                    case GUARD,CHECKPOINT,RESTROOM,SHOWERS,INTAKE -> rng.nextInt(2);
                    case ARCHIVE,LIBRARY,CHAPEL,ADMIN -> 2*shape.levels()-1-rng.nextInt(2);
                    default -> next;
                };
                Family neighbor=switch(family) {
                    case JANITOR -> RESTROOM;
                    case LAUNDRY -> SHOWERS;
                    case VISITATION -> INTAKE;
                    case GUARD -> CHECKPOINT;
                    case CLOTH -> WORKSHOP;
                    default -> null;
                };
                for(var other:rooms) if(other.family()==neighbor)
                    next=2*((other.floor()-6)/shape.separation())+(other.side()>0?1:0);
            }
            search: for (int j=0;j<2*shape.levels();j++) {
                int band=(next+j)%(2*shape.levels());
                int side=band%2==0 ? -1 : 1, floor=shape.floor(band/2);
                for (int at=-49+family.width/2;at<=26-family.width/2;at++) {
                    var room=new Room(family,side,floor,at);
                    if (!fits(room)) continue;
                    rooms.add(room);
                    remaining-=fittings(family);
                    if(stash) stores--;
                    next=(band+1)%(2*shape.levels());
                    break search;
                }
            }
        }
        return List.copyOf(rooms);
    }

    private Family draw(List<Family> choices,RoomProgram p,SplittableRandom rng) {
        int total=0;
        for(var f:choices) total+=p.rooms().get(RoomProgram.id(f)).weight();
        int at=rng.nextInt(total);
        for(int i=0;i<choices.size();i++)
            if((at-=p.rooms().get(RoomProgram.id(choices.get(i))).weight())<0) return choices.remove(i);
        throw new AssertionError();
    }

    void build(CourtRooms out,int radius,CourtNetwork.Builder builder,int crosslinks,int serviceRoutes,int annexes,boolean upper,long seed) {
        for (int side:new int[]{-1,1}) {
            out.wing(side);
            int end=shape.door()-1;
            for (int level=0;level<shape.levels();level++) {
                int floor=shape.floor(level);
                out.box("spine",8,floor,-49,end+1,floor+shape.height()+1,rear+2,WALL,50);
                out.box("walk",9,floor,-48,end,floor,rear+1,FLOOR,52);
                out.box("clear",9,floor+1,-48,end,floor+shape.height(),rear+1,AIR,54);
                for (int at=-46;at<rear;at+=builder.interval)
                    out.box("lamp",10,floor,at,10,floor,at,LIGHT,53);
                var settings=shape.program();
                if(settings!=null) {
                    var windows=new SplittableRandom(seed ^ (floor*307L+side));
                    // Keep support, floor and collision. Expose the service side of the tall spine.
                    if(windows.nextInt(100)<settings.exposure())
                        for(int at=1;at<rear-5;at+=7)
                            out.box("overlook",8,floor+2,at,8,floor+shape.height(),at+3,GLASS,53);
                    if(windows.nextInt(100)<settings.rupture())
                        for(int at=-40;at<-10;at+=10)
                            out.box("low_lintel",9,floor+4,at,end,floor+4,at+1,IRON,55);
                }
                if (level>0) out.corridor(4,floor,-46,10,-46);
                if (level+1<shape.levels()) {
                    out.corridor(4,floor,-7,4,-4);
                    out.corridor(4,floor,-4,10,-4);
                    for (int i=0;i<shape.separation();i++) out.step(floor+i+1,-9-i,STAIR_NORTH);
                    out.corridor(4,floor+shape.separation(),-46,4,-9-shape.separation());
                }
                if ((upper ? shape.levels()-1-level : level)<crosslinks) {
                    out.corridor(-radius,floor,rear,10,rear);
                    if(settings!=null && level>0 && new SplittableRandom(seed+level).nextInt(100)<settings.exposure()) {
                        out.box("span",-radius,floor,rear-1,-4,floor,rear+1,DECK,55);
                        for(int edge:new int[]{rear-2,rear+2})
                            out.box("span_rail",-radius,floor+2,edge,-4,floor+3,edge,GLASS,55);
                    }
                }
                if (level*2+(side>0 ? 1 : 0)<serviceRoutes) {
                    out.corridor(4,floor,10,10,10);
                    out.corridor(4,floor,10,4,24);
                    out.corridor(4,floor,24,10,24);
                }
            }
            out.corridor(-2,6,-4,10,-4);
            out.corridor(-2,12,5,4,5);
            for (int i=0;i<6;i++) out.step(7+i,-2+i,STAIR_SOUTH);
            if (side<0 ? annexes>=1 : annexes==2) {
                int center=radius+10;
                builder.box("annex",side*center-16,6,rear+5,side*center+16,32,rear+37,WALL,15);
                builder.box("atrium",side*center-15,7,rear+6,side*center+15,30,rear+36,AIR,20);
                builder.box("annex_floor",side*center-15,6,rear+6,side*center+15,6,rear+36,FLOOR,21);
                builder.box("annex_sky",side*center-15,31,rear+6,side*center+15,31,rear+36,SKY,25);
                out.corridor(10,6,rear,10,rear+6);
            }
        }
        for (int i=0;i<shape.voidLayers();i++) {
            int y=18+12*i;
            if (y+6>=builder.courtHeight-2) break;
            int at=radius-5-i*3;
            builder.box("remote_bridge",1-radius,y,at,radius-1,y,at+1,DECK,41);
            if(builder.expanded) {
                builder.box("remote_rail",2-radius,y+1,at,radius-2,y+1,at,RAIL_NORTH,43);
                builder.box("remote_rail",2-radius,y+1,at+1,radius-2,y+1,at+1,RAIL_SOUTH,43);
            }
            for (int side:new int[]{-1,1}) {
                int x=side*(radius-1);
                builder.box("blind_gallery",x,y+1,1-radius,x,y+5,radius-1,CELL_BRICK,42);
                for (int z=3-radius;z<radius-1;z+=4) {
                    if(out.backed()) {
                        builder.box("cage_lamp",x-side,y+3,z,x-side,y+3,z,side<0 ? CAGE_EAST : CAGE_WEST,44);
                    } else {
                        builder.box("lit_bay",x,y+2,z,x,y+3,z,LIGHT,43);
                        builder.box("screen",x-side,y+2,z,x-side,y+3,z,BARS,44);
                    }
                }
            }
        }
    }
}
