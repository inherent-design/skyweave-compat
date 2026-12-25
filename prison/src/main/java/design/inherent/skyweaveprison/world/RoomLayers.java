/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import java.util.*;
import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.*;
import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.Material.*;

/** A single complex's optional writes. Charge entire proposals before district clipping. */
final class RoomLayers {
    private final Dressing settings;
    private final long seed;
    private final Map<Long,Cost> chunks=new HashMap<>();
    private final Cost total=new Cost();
    private int details,tables;

    CourtNetwork.Layers report(CourtNetwork.Socket socket,int fittings,int processing,int caches,int bays) {
        return new CourtNetwork.Layers(socket.main().blockX(),socket.main().blockZ(),fittings,processing,caches,bays,
                total.tables,total.boxes,total.blocks,total.lights,details-total.boxes,tables-total.tables);
    }
    private static final class Cost {
        int boxes,blocks,lights,tables;
        void add(int size,boolean light,boolean table) {
            if (table) tables++;
            else { boxes++; blocks+=size; if (light) lights++; }
        }
    }

    RoomLayers(Dressing settings,long seed) {
        this.settings=settings;
        this.seed=seed ^ ((long)settings.variant()<<32);
    }

    private long key(CourtRooms.Room room,int slot) {
        return seed ^ (long)room.side()*0x94d049bb133111ebL ^ ((long)room.floor()<<24)
                ^ ((room.center()+64L)<<12) ^ slot;
    }

    // A separate random stream per room, layer and slot keeps other rolls stable.
    boolean choose(CourtRooms.Room room,int slot,boolean furniture) {
        int chance=furniture ? settings.furniturePercent() : settings.detailPercent();
        if(furniture && settings.program().isPresent()) {
            var condition=settings.program().get().resolve(seed ^ ((long)settings.variant()<<32),room).condition();
            if(condition.equals("abandoned")) chance/=3;
            if(condition.equals("staffed")) chance=Math.min(100,chance*5/4);
        }
        return new SplittableRandom(key(room,slot+(furniture?2048:0))).nextInt(100)<chance;
    }

    private boolean reserve(HousingSurvey.Wing frame,int center,int x,int z,int x1,int z1,
                            int size,boolean light,boolean table) {
        if (!table) details++;
        if (table ? total.tables>=settings.extraFittings() :
                total.boxes>=256 || total.blocks+size>settings.detailBlocks() || light && total.lights>=settings.lamps())
            return false;
        var a=frame.point(x,0,center+z);
        var b=frame.point(x1,0,center+z1);
        int left=Math.min(a.x(),b.x())>>4,right=Math.max(a.x(),b.x())>>4;
        int first=Math.min(a.z(),b.z())>>4,last=Math.max(a.z(),b.z())>>4;
        for (int i=left;i<=right;i++) for (int j=first;j<=last;j++) {
            var c=chunks.computeIfAbsent(((long)i<<32)^Integer.toUnsignedLong(j),ignored->new Cost());
            if (table ? c.tables>=2 : c.boxes>=32 || c.blocks+size>192 || light && c.lights>=2) return false;
        }
        total.add(size,light,table);
        for (int i=left;i<=right;i++) for (int j=first;j<=last;j++)
            chunks.get(((long)i<<32)^Integer.toUnsignedLong(j)).add(size,light,table);
        return true;
    }

    void furnish(CourtRooms out,CourtRooms.Room room,CourtNetwork.Socket socket) {
        var frame=new HousingSurvey.Wing("",socket,room.side(),room.floor());
        var f=room.family();
        int r=f.width/2,end=f.depth-1;
        // Blank wall courses only. Keep the door, floor, cell partitions and panel clear.
        Material finish=switch (f) {
            case DOUBLE,GALLERY,SPLIT,ISOLATION -> CELL_BRICK;
            case RADIAL,CHECKPOINT,GUARD,EXECUTION -> IRON;
            case DORM,INTAKE,VISITATION,CHAPEL -> WOOD;
            case MESS,KITCHEN,INFIRMARY,RESTROOM,SHOWERS,JANITOR -> QUARTZ;
            case MAINTENANCE,FORGE,WORKSHOP -> TRIM;
            case CLOTH,LAUNDRY -> WOOL;
            case LIBRARY,ARCHIVE,ADMIN -> BOOKS;
        };
        for (int side:new int[]{-1,1}) {
            for (int x=2;x<=end-2;x+=5) {
                int slot=x*2+(side+1)/2;
                if (!choose(room,slot,false)) continue;
                int y= Math.min(5,f.height-2);
                int stop=Math.min(end-1,x+3);
                if (reserve(frame,room.center(),x,side*r,stop,side*r,stop-x+1,false,false))
                    out.box("detail/band",x,y,side*r,stop,y,side*r,finish,85);
            }
        }
        if (choose(room,200,false) && reserve(frame,room.center(),2,0,2,0,1,true,false)) {
            out.box("detail/ceiling",2,f.height-1,0,2,f.height-1,0,LIGHT,86);
            if(out.backed()) out.box("detail/cap",2,f.height,0,2,f.height,0,WALL,49);
        }

        // Keep the central aisle and the end returns clear. Complete bays vary together.
        if (f==CourtRooms.Family.MESS) {
            for (int at=5;at<=end-5;at+=7) for (int lane:new int[]{-5,4}) {
                if (!choose(room,300+at*2+(lane>0?1:0),true)) continue;
                for (int dx:new int[]{-2,2}) {
                    // A full armrest replaces just the last slab of each three-seat bench.
                    out.box("seating/armrest",at+dx,1,lane+1,at+dx,1,lane+1,WOOD,84);
                }
            }
        }
        if (f==CourtRooms.Family.DORM) {
            for (int at=4;at<end-3;at+=5) for (int lane:new int[]{-6,6})
                if (choose(room,400+at*2+(lane>0?1:0),true))
                    out.box("seating/headboard",at+3,2,lane,at+3,4,lane,TRIM,84);
        }
        // Positions reserved in the family plan. No extra processing or inventory.
        int table=switch (f) {
            case KITCHEN -> 6;
            case GUARD -> 8;
            case LAUNDRY -> 9;
            case WORKSHOP,CLOTH,FORGE -> 7;
            case LIBRARY,ARCHIVE,ADMIN -> 8;
            case INFIRMARY -> 2;
            default -> -1;
        };
        if (table>=0 && choose(room,0,true)) {
            tables++;
            if (out.spareFitting() && reserve(frame,room.center(),table,-2,table,-2,1,false,true))
                out.extraTable(table,-2,key(room,2048)|1L);
        }
    }
}
