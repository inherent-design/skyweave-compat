/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import java.util.*;
import java.util.function.BiFunction;

/** Locate ordinary rolls without building all intervening districts. Resolve
 * both the owner and the clipped doorway before returning a review position. */
public record HousingSurvey(int ring,int cells,int anchors,List<Wing> wings) {
    public HousingSurvey { wings=List.copyOf(wings); }

    public record Wing(String family,CourtNetwork.Socket socket,int side,int floor) {
        /** Absolute X/Z and standing Y relative to the profile offset. */
        public PrisonSpatialPlan.Point point(int depth,int rise,int across) {
            int x=side*(socket.radius()+socket.doorDepth()+depth),z=20+socket.radius()+across;
            for (int i=0;i<socket.turns();i++) {int tmp=x; x=-z; z=tmp;}
            return new PrisonSpatialPlan.Point(socket.main().blockX()+x,17+floor+rise,socket.main().blockZ()+z);
        }

        /** From the ground hall below the exit to the actual
         * housing door. High wings take the whole service stair twice. */
        public List<PrisonSpatialPlan.Point> approach() {
            return approach(0);
        }

        /** Other room doors open along the same outer corridor. */
        List<PrisonSpatialPlan.Point> approach(int across) {
            int depth=socket.doorDepth(),center=-socket.radius()-depth;
            int separation=socket.shape()==null ? 30 : socket.shape().separation();
            var path=new ArrayList<PrisonSpatialPlan.Point>();
            path.add(point(center,-floor,-socket.radius()-16));
            path.add(point(center,-floor,-12));
            path.add(point(-depth-4,-floor,-12));
            path.add(point(-depth-4,6-floor,-4));
            path.add(point(4-depth,6-floor,-4));
            for (int base=6;base<floor;base+=separation) {
                if (socket.shape()!=null)
                    path.add(point(4-depth,base+separation-floor,-9-separation));
                path.add(point(4-depth,base+separation-floor,-46));
                path.add(point(10-depth,base+separation-floor,-46));
                if (base+separation<floor) {
                    path.add(point(10-depth,base+separation-floor,-4));
                    path.add(point(4-depth,base+separation-floor,-4));
                }
            }
            if (floor==6) path.add(point(10-depth,0,-4));
            if (socket.shape()==null || across!=(floor==6 ? -4 : -46)) path.add(point(10-depth,0,across));
            path.add(point(0,0,across));
            return List.copyOf(path);
        }

        public List<PrisonSpatialPlan.Point> rearLoop() {
            if (!family.equals("gallery") && !family.equals("radial"))
                throw new IllegalStateException("No inspection loop for "+family);
            // Pass the stair guards down the central aisle before turning
            // to skirt the glass booth or cross beneath the gallery bridge.
            int lane=family.equals("radial") ? -4 : -2;
            return List.of(point(-2,0,0),point(14,0,0),point(14,0,lane),point(37,0,lane),
                    point(37,0,24),point(-2,0,24),point(-2,0,0));
        }
    }

    /** Resolve the doors of this one fitted complex only. This path never
     * calls the provider or searches other regions. */
    static List<Wing> local(CourtNetwork.Socket socket,long seed,RoomPolicy policy) {
        return socket.program(seed,policy).stream().filter(room->WingRoutes.housing(room.family()))
                .map(room->new Wing(room.family().name().toLowerCase(Locale.ROOT),socket,room.side(),room.floor())).toList();
    }

    static HousingSurvey find(MainIslands source,long seed,RoomPolicy policy,int rx,int rz,
                              BiFunction<Integer,Integer,CourtNetwork.District> district) {
        // One projected district occupies 2048 Overworld blocks. Bound the
        // union of all queries to 32x32 provider cells including halo and
        // alignment. Retain even rejected cells only for this one survey.
        long span=(31L-2L*source.halo())*source.spacing();
        if (span<2048) throw new IllegalStateException("Housing survey exceeds provider cell budget");
        int limit=(int)Math.min(8,(span/2048-1)/2);
        var cells=new HashMap<Long,Optional<MainIslands.Main>>();
        var cached=source.source() instanceof MainIslands.Regional ? source : new MainIslands(source.spacing(),source.halo(),(x,z)->{
            long key=((long)x<<32)|Integer.toUnsignedLong(z);
            return cells.computeIfAbsent(key,k->Optional.ofNullable(source.source().accepted(x,z))).orElse(null);
        });
        var found=new LinkedHashMap<String,Wing>();
        int anchors=0;
        for (int ring=0;ring<=limit;ring++) {
            for (int dx=-ring;dx<=ring;dx++) for (int dz=-ring;dz<=ring;dz++) {
                if (Math.max(Math.abs(dx),Math.abs(dz))!=ring) continue;
                int x=Math.multiplyExact(Math.addExact(rx,dx),2048);
                int z=Math.multiplyExact(Math.addExact(rz,dz),2048);
                int loX=Math.max(-30_000_000,x),loZ=Math.max(-30_000_000,z);
                int hiX=Math.min(29_999_999,x+2047),hiZ=Math.min(29_999_999,z+2047);
                if (loX>hiX || loZ>hiZ) continue;
                var cursor=cached.query(loX,loZ,hiX,hiZ);
                var owners=new ArrayList<MainIslands.Main>();
                while (!cursor.done()) for (var main:cursor.read(32))
                    if (main.x()>=loX && main.x()<=hiX && main.z()>=loZ && main.z()<=hiZ) owners.add(main);
                owners.sort(Comparator.comparingInt((MainIslands.Main a)->a.key().cellX()).thenComparingInt(a->a.key().cellZ()));
                for (var main:owners) {
                    anchors++;
                    var random=CourtRooms.roomRandom(seed^main.key().seed());
                    for (var room:CourtRooms.program(policy,random)) {
                        if (room.family()!=CourtRooms.Family.GALLERY && room.family()!=CourtRooms.Family.RADIAL) continue;
                        String name=room.family().name().toLowerCase(Locale.ROOT);
                        if (found.containsKey(name)) continue;
                        var socket=district.apply(rx+dx,rz+dz).complexes().stream()
                                .filter(s->s.main().equals(main)).findFirst().orElseThrow();
                        var wing=new Wing(name,socket,room.side(),room.floor());
                        var door=wing.point(0,0,0);
                        var plan=district.apply(door.x()>>8,door.z()>>8).structure();
                        var shells=plan.volumes().stream().filter(v->v.id().startsWith("room/")
                                && v.box().contains(door.x()&255,door.y(),door.z()&255)).toList();
                        if (shells.size()!=1 || !shells.getFirst().id().startsWith("room/"+name+"_"))
                            throw new IllegalStateException("Mismatched "+name+" shell at "+door);
                        found.put(name,wing);
                        if (found.size()==2) return new HousingSurvey(ring,cells.size(),anchors,List.copyOf(found.values()));
                    }
                }
            }
        }
        return new HousingSurvey(limit,cells.size(),anchors,List.copyOf(found.values()));
    }
}
