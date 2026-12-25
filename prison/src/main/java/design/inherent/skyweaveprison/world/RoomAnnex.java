/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.Material.*;
import static design.inherent.skyweaveprison.world.CourtRooms.*;

/** Rear support rooms occupy the host's reserved band. No ticking prop or autonomous equipment. */
final class RoomAnnex {
    private RoomAnnex() {}

    static void build(CourtRooms out,Room room,RoomProgram.State state) {
        var f=room.family();
        int end=f.depth-1,r=f.width/2;
        if(state.marked()) {
            out.box("institution/lintel",0,4,-2,0,4,2,IRON,88);
            out.box("institution/stripe",0,4,room.side(),0,4,room.side(),out.backed()?ENAMEL:WOOL,89);
        }
        var material=switch(f) {
            case GUARD,ISOLATION,MAINTENANCE,FORGE,CHECKPOINT,EXECUTION -> IRON;
            case KITCHEN,SHOWERS,INFIRMARY,JANITOR,RESTROOM -> QUARTZ;
            case ADMIN,ARCHIVE,LIBRARY,INTAKE -> BOOKS;
            case DORM,LAUNDRY,CLOTH -> WOOL;
            default -> WOOD;
        };
        // Replace a wall course, never a work position, window, entry or hidden panel.
        int lane=state.layout()%2==0 ? -r : r;
        if(f==Family.KITCHEN) lane=-r;
        if(f==Family.MESS) lane=r;
        int stop=Math.min(end-1,7);
        if(out.abandoned()) {
            out.box("decay/patch",2,2,lane,stop,3,lane,MASONRY,86);
            out.box("decay/seam",3,2,lane,4,2,lane,TRIM,87);
        } else {
            out.box("stock/rack",2,2,lane,stop,2,lane,material,86);
            if(state.condition().equals("staffed")) {
                out.box("stock/shelf",2,3,lane,stop,3,lane,WOOD,86);
                for(int i=2;i<=stop;i+=2) out.box("stock/load",i,4,lane,i,4,lane,material,87);
            }
        }
        String name=state.attachment();
        if(name.isEmpty()) return;
        int a=end+1,b=end+8;
        boolean yard=name.equals("exercise"),lift=name.equals("lift");
        int top=yard?Math.min(12,f.height-1):lift?10:6;
        out.box("annex/"+name,end,0,-4,b,top,4,WALL,88);
        out.box("annex_clear",a,1,-3,b-1,top-1,3,AIR,89);
        out.box("annex_floor",end,0,-3,b-1,0,3,FLOOR,89);
        out.box("annex_door",end,1,-1,end,3,1,AIR,90);
        int lamp=out.backed()?top-1:top;
        out.box("annex_light",a+3,lamp,0,a+3,lamp,0,LIGHT,90);
        switch(name) {
            case "exercise" -> {
                out.box("court_cap",a,top,-3,b-1,top,3,SKY,91);
                out.box("wall_bars",a+1,1,3,b-2,4,3,BARS,90);
                out.box("court_seat",a,1,-3,b-2,1,-3,BENCH,90);
            }
            case "lift" -> {
                out.box("lift_screen",a+3,1,-3,a+3,5,3,CROSS_BARS,90);
                for(int i:new int[]{-2,2}) out.box("guide",b-1,1,i,b-1,top-1,i,IRON,90);
                out.box("landing",a+4,top-2,-3,b-2,top-2,3,DECK,90);
            }
            case "plant" -> {
                out.box("boiler",a+2,1,1,b-1,3,3,IRON,90);
                out.box("duct",a,4,2,b-1,5,2,TRIM,90);
            }
            case "morgue" -> {
                out.box("drawers",a,1,3,b-1,4,3,IRON,90);
                out.box("gurney",a+2,1,0,b-2,1,1,QUARTZ,90);
            }
            case "holding","evidence" -> {
                out.box("cage",a+2,1,1,a+2,5,3,CROSS_BARS,90);
                out.box("holding_bench",a+3,1,3,b-1,1,3,name.equals("holding")?BENCH:BOOKS,90);
            }
            case "recreation","interview" -> {
                out.box("game_table",a+2,1,0,a+4,1,0,WOOD,90);
                for(int side:new int[]{-2,2}) out.box("seat",a+2,1,side,a+4,1,side,BENCH,90);
                if(name.equals("interview")) out.box("screen",a+1,2,3,b-2,4,3,GLASS,90);
            }
            case "changing" -> {
                out.box("lockers",a,1,3,b-1,4,3,TRIM,90);
                out.box("bench",a+1,1,1,b-2,1,1,BENCH,90);
            }
            case "loading" -> {
                out.box("pallet",a+1,1,1,b-1,1,3,WOOD,90);
                out.box("freight",a+2,2,2,b-2,3,3,TRIM,90);
            }
            case "pantry" -> {
                for(int y=1;y<=5;y+=2) out.box("rack",a,y,2,b-1,y,3,WOOD,90);
                out.box("cold_store",b-1,1,0,b-1,4,1,QUARTZ,90);
            }
            default -> throw new IllegalStateException(name);
        }
        out.supply(b-2,-3);
    }
}
