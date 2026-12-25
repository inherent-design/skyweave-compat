/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import design.inherent.skyweaveprison.world.PrisonSpatialPlan.Point;

/** Read the room program for one known socket. Coordinates use standing Y
 * relative to the profile, just like the housing survey. No chunk access. */
public final class RoomDirectory {
    private RoomDirectory() {}

    public enum Level {
        LOWER(6), MIDDLE(36), UPPER(66), FOURTH(-1), FIFTH(-1), SIXTH(-1);

        public static Level[] legacy() { return new Level[]{LOWER,MIDDLE,UPPER}; }
        public static Level[] available(CourtNetwork.Socket socket) {
            return socket.shape()==null ? legacy() : java.util.Arrays.copyOf(values(),socket.shape().levels());
        }
        public int floor(CourtNetwork.Socket socket) {
            if (ordinal()>=available(socket).length) throw new IllegalArgumentException("No such occupied band");
            return socket.shape()==null ? floor : socket.shape().floor(ordinal());
        }

        final int floor;
        Level(int floor) { this.floor=floor; }
        public String label() { return name().charAt(0)+argument().substring(1); }
        public int standingY(int offset) { return 17+floor+offset; }
        public String argument() { return name().toLowerCase(Locale.ROOT); }
    }

    public record Door(String family, String name, int side, List<Point> route) {
        public Door { route=List.copyOf(route); }
        public Point entrance() { return route.getLast(); }
        public Point firstStair() { return route.get(2); }
    }

    public static String heading(CourtNetwork.Socket socket) {
        return switch (socket.turns()) {
            case 0 -> "south";
            case 1 -> "west";
            case 2 -> "north";
            case 3 -> "east";
            default -> throw new IllegalArgumentException("Unknown court rotation");
        };
    }

    /** The exact court command arrives two blocks east or west in world
     * coordinates. Go around the white trigger before joining the stair lanes. */
    public static List<Point> entryToHall(CourtNetwork.Socket socket) {
        var main=socket.main();
        int x=socket.approachX()-main.blockX(), z=0;
        // Express the actual arrival in the chamber's local axes.
        for (int turn=0;turn<socket.turns();turn++) {
            int oldX=x;
            x=z;
            z=-oldX;
        }
        var path=new ArrayList<Point>();
        int rise=socket.rise();
        path.add(chamber(socket,x,rise,z));
        if (rise==0) {
            if (z<0) {
                x=-2;
                path.add(chamber(socket,x,0,z));
            }
            if (x!=0) {
                path.add(chamber(socket,x,0,2));
                path.add(chamber(socket,0,0,2));
            }
        } else {
            // The descending lane starts at local X -4.
            // From the opposite side cross the landing two blocks forward.
            if (x>0) {
                z=2;
                path.add(chamber(socket,x,rise,z));
            }
            path.add(chamber(socket,-4,rise,z));
            for (int y=rise;y>0;y-=24) {
                path.add(chamber(socket,-4,y-12,-16));
                path.add(chamber(socket,4,y-12,-16));
                path.add(chamber(socket,4,y-24,0));
                if (y>24) path.add(chamber(socket,-4,y-24,0));
            }
            path.add(chamber(socket,4,0,2));
            path.add(chamber(socket,0,0,2));
        }
        path.add(chamber(socket,0,0,4));
        return List.copyOf(path);
    }

    /** Index of the next waypoint in travel order. The path size means
     * arrival. Zero means the feet do not identify a unique move. Standing
     * heights, including half steps, are relative to the profile offset. */
    public static int nextMove(List<Point> path,int x,double y,int z) {
        int found=0;
        for (int i=1;i<path.size();i++) {
            var from=path.get(i-1);
            var to=path.get(i);
            // Half-open segments put a turn on its outgoing leg.
            if (x==to.x() && z==to.z()) continue;
            if (x<Math.min(from.x(),to.x()) || x>Math.max(from.x(),to.x())
                    || z<Math.min(from.z(),to.z()) || z>Math.max(from.z(),to.z())) continue;
            var low=from.y()<to.y() ? from : to;
            int distance=Math.abs(x-low.x())+Math.abs(z-low.z());
            int rise=Math.abs(from.y()-to.y());
            int span=Math.abs(from.x()-to.x())+Math.abs(from.z()-to.z());
            if (rise>=12 && span==rise+5) {
                if (!flight(low.y(),distance-4,rise,y)) continue;
            } else if (!standing(low.y(),rise,distance,y)) continue;
            if (found!=0) return 0;
            found=i;
        }
        var last=path.getLast();
        if (x==last.x() && y==last.y() && z==last.z()) return found==0 ? path.size() : 0;
        return found;
    }

    // Count from the low end even when descending. Compare with the
    // generated floor at each block in CourtNetworkTest. Never interpolate
    // height across a landing or match a nearby parallel corridor.
    private static boolean standing(int base,int rise,int distance,double y) {
        return switch (rise) {
            case 0 -> y==base;
            case 6 -> flight(base,distance,6,y);
            // NodeStairs starts at local Z -3 from 0 or -14 from -16.
            case 12 -> flight(base,distance-((base-17)%24==0 ? 2 : 1),12,y);
            case 30 -> {
                // Service stair starts five blocks from the turn. Each
                // group of ten steps ends in a three-block landing.
                if (distance<=4) yield y==base;
                int along=distance-5;
                yield flight(base+10*(along/13),along%13+1,10,y);
            }
            default -> false;
        };
    }

    private static boolean flight(int base,int tread,int height,double y) {
        if (tread<=0) return y==base;
        if (tread>height) return y==base+height;
        return y==base+tread || y==base+tread-0.5;
    }

    private static Point chamber(CourtNetwork.Socket socket,int x,int rise,int z) {
        for (int turn=0;turn<socket.turns();turn++) {
            int oldX=x;
            x=-z;
            z=oldX;
        }
        return new Point(socket.main().blockX()+x,17+rise,socket.main().blockZ()+z);
    }

    static List<Door> doors(CourtNetwork.Socket socket, long seed, RoomPolicy policy, Level level) {
        return doors(socket,seed,policy,level.floor(socket));
    }

    static List<Door> doors(CourtNetwork.Socket socket,long seed,RoomPolicy policy,int floor) {
        return socket.program(seed,policy).stream()
                .filter(room -> room.floor()==floor)
                .sorted(Comparator.comparingInt(CourtRooms.Room::side).reversed()
                        .thenComparingInt(CourtRooms.Room::center))
                .map(room -> {
                    var family=room.family().name().toLowerCase(Locale.ROOT);
                    var wing=new HousingSurvey.Wing(family,socket,room.side(),room.floor());
                    return new Door(family,label(room.family()),room.side(),wing.approach(room.center()));
                }).toList();
    }

    static String label(CourtRooms.Family family) {
        return switch (family) {
            case DOUBLE -> "Double-loaded cells";
            case GALLERY -> "Stacked gallery";
            case SPLIT -> "Split-level cells";
            case RADIAL -> "Radial cells";
            case DORM -> "Dormitory";
            case ISOLATION -> "Isolation cells";
            case GUARD -> "Guard room";
            case CHECKPOINT -> "Checkpoint";
            case RESTROOM -> "Restroom";
            case SHOWERS -> "Showers";
            case MESS -> "Mess hall";
            case KITCHEN -> "Kitchen";
            case JANITOR -> "Janitorial supplies";
            case MAINTENANCE -> "Maintenance";
            case LAUNDRY -> "Laundry";
            case ADMIN -> "Administration";
            case INTAKE -> "Intake and property";
            case INFIRMARY -> "Infirmary";
            case VISITATION -> "Visitation";
            case FORGE -> "Forge";
            case CLOTH -> "Weaving room";
            case WORKSHOP -> "Workshop";
            case ARCHIVE -> "Staff archive";
            case LIBRARY -> "Library";
            case CHAPEL -> "Chapel";
            case EXECUTION -> "Execution chamber";
        };
    }
}
