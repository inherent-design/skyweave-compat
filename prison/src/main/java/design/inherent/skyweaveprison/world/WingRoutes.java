/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import java.util.List;
import java.util.SplittableRandom;
import static design.inherent.skyweaveprison.world.CourtRooms.Family.*;
import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.Material.*;

/** Construction 3 connectors. Coordinates start at the outer court wall,
 * with positive X pointing out of the selected wing. Rooms start at X=12.
 * Both wings stay inside the original X=53, Z=-51..31 reservation. */
final class WingRoutes {
    private final CourtRooms rooms;
    private final int radius;

    WingRoutes(CourtRooms rooms,int radius) {
        this.rooms=rooms;
        this.radius=radius;
    }

    void build(List<CourtRooms.Room> program,RoutePolicy policy,long seed,int nodeRise) {
        boolean upper=new SplittableRandom(seed^0x45cda41e728b9b1eL).nextInt(100)<policy.upperCrossing();
        for (int side:new int[]{-1,1}) {
            rooms.wing(side);
            // Cut behind the court, never through its ceiling or chamber.
            if (nodeRise==48) {
                // Turn outside the stairwell and cross over the court threshold.
                int turn=10-radius, over=-8-radius;
                passage("tower_branch",turn,36,-46,4,-46);
                passage("tower_side",turn,36,-46,turn,over);
                passage("tower_link",-radius,36,over,turn,over);
            } else cross(36);
            if (upper) cross(66);
            for (int base:new int[]{36,66}) {
                int last=-49;
                for (var room:program) {
                    if (room.side()!=side || room.floor()!=base) continue;
                    switch (room.family()) {
                        case MESS, LAUNDRY, ADMIN, INTAKE, INFIRMARY, VISITATION, FORGE,
                                CLOTH, WORKSHOP, ARCHIVE, LIBRARY, CHAPEL, EXECUTION -> {
                            int lane=room.center()+room.family().width/2-2;
                            // Meet the exact built rear landing of the room flight.
                            passage("dispatch",12+room.family().depth-2,base+6,lane,48,lane);
                            last=Math.max(last,lane);
                        }
                        case MAINTENANCE -> inspection();
                        default -> {}
                    }
                }
                if (last>-49) {
                    passage("service_spine",48,base+6,-49,48,last);
                    passage("service_top",38,base+6,-49,48,-49);
                    for (int i=1;i<=6;i++) step(30+i,base+i,-49,false);
                    passage("service_foot",10,base,-49,29,-49);
                    passage("service_turn",10,base,-49,10,-46);
                }
            }
            for (var room:program) if (room.side()==side && room.center()==0 && housing(room.family()))
                housingReturn(room);
        }
        rooms.wing(-1);
        checkpoint();
    }

    static boolean housing(CourtRooms.Family family) {
        return switch (family) {
            case DOUBLE, GALLERY, SPLIT, ISOLATION, DORM, RADIAL -> true;
            default -> false;
        };
    }

    private void housingReturn(CourtRooms.Room room) {
        int x=12+room.family().depth-4;
        int floor=room.floor();
        int wall=room.family().width/2;
        passage("housing_exit",x,floor,wall,x,24);
        passage("housing_return",10,floor,24,x,24);
        if (floor==6) passage("housing_turn",10,6,20,10,24);
    }

    private void checkpoint() {
        // Staff door between the booth and guard room, clear of the desk,
        // equipment cache and observation glass.
        passage("staff_door",14,6,-39,14,-36);
        passage("guard_exit",26,6,-31,36,-31);
        passage("guard_turn",36,6,-43,36,-31);
        passage("guard_foot",33,6,-43,36,-43);
        for (int i=1;i<=6;i++) step(32-i,6+i,-43,true);
        passage("checkpoint_overlook",22,12,-43,24,-43);
    }

    private void inspection() {
        // Enter from the gap beside the laundry. The deck stops three
        // blocks before the maintenance partition and cannot bypass it.
        passage("inspection_link",22,42,-25,48,-25);
        passage("inspection_entry",22,42,-28,22,-25);
        rooms.box("inspection_deck",21,42,-36,23,42,-30,DECK,82);
        for (int edge:new int[]{20,24})
            rooms.box("inspection_guard",edge,42,-36,edge,44,-29,TRIM,83);
        rooms.box("inspection_stop",20,42,-37,24,44,-37,TRIM,83);
    }

    private void cross(int floor) {
        passage("cross_wing",-radius,floor,-46,4,-46);
    }

    /** Keep the casing below room shell priority. Only the defined three-wide
     * floor and clear opening cut the interface. Fittings keep their ownership. */
    private void passage(String name,int x,int floor,int z,int endX,int endZ) {
        if (endX<x || endZ<z || x!=endX && z!=endZ) throw new IllegalArgumentException("Invalid passage");
        rooms.box(name+"_shell",x-2,floor,z-2,endX+2,floor+4,endZ+2,WALL,49);
        rooms.box(name+"_floor",x-1,floor,z-1,endX+1,floor,endZ+1,FLOOR,82);
        rooms.box(name+"_air",x-1,floor+1,z-1,endX+1,floor+3,endZ+1,AIR,83);
        for (int i=2;i<=endX-x+endZ-z;i+=9) {
            int u=endX==x?x:x+i;
            int v=endZ==z?z:z+i;
            rooms.box(name+"_guide",u,floor,v,u,floor,v,LIGHT,84);
        }
    }

    private void step(int x,int floor,int z,boolean inward) {
        rooms.box("service_stair",x,floor-1,z-2,x,floor+4,z+2,TRIM,85);
        rooms.box("service_step",x,floor,z-1,x,floor,z+1,inward?STAIR_WEST:STAIR_EAST,86);
        rooms.box("service_clear",x,floor+1,z-1,x,floor+3,z+1,AIR,87);
        if (floor%3==0) rooms.box("service_light",x,floor+2,z-2,x,floor+2,z-2,LIGHT,88);
    }
}
