package design.inherent.skyweaveprison.world;

import static design.inherent.skyweaveprison.world.CourtRooms.Family;
import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.*;
import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.Material.*;

/** Room-local details. Depth runs in +X, the door is centered on Z=0. */
final class RoomInterior {
    private final CourtRooms out;
    private final Family family;
    private final int r, end, roof, version;

    RoomInterior(CourtRooms out,Family family,int version) {
        this.version=version;
        this.out=out; this.family=family;
        r=family.width/2; end=family.depth-1; roof=family.height-1;
    }

    private void put(int x,int y,int z,int x1,int y1,int z1,Material material,int priority) {
        if (x<0 || x1>end || z < -r || z1>r || y<0 || y1>roof)
            throw new IllegalArgumentException("Out of bounds in "+family);
        out.box("interior",x,y,z,x1,y1,z1,material,priority);
    }
    private void fit(int x,int z,Fixture type,int facing) {
        if (x<1 || x>=end || z<=-r || z>=r) throw new IllegalArgumentException("Fitting outside "+family);
        // The provider points FACING at the tank. The room specifies the
        // open side of the bowl, before reflection and court rotation.
        if (version>=10) facing=workFace(type,z,facing);
        if (version>=8 && type==Fixture.TOILET) facing=(facing+2)&3;
        // Refurbished points these states at the plumbing, just like the toilet tank.
        if (version>=17 && (type==Fixture.SINK || type==Fixture.BASIN)) facing=(facing+2)&3;
        out.fit(x,z,type,facing);
    }

    // Local +X points into the room. CourtRooms reflects that axis, then the builder rotates it.
    private int workFace(Fixture role,int across,int alongRun) {
        return switch (role) {
            case BASIN -> 3;
            case SINK,STOVE,TOILET,LOOM,FURNACE,ANVIL -> across<0 ? 2 : 0;
            case DESK -> 3;
            case TABLE -> across==0 ? alongRun : across<0 ? 2 : 0;
            default -> alongRun;
        };
    }

    void build() {
        boolean high=version>=4;
        Material bench=high ? BENCH : WOOD;
        out.box("room/"+family.name().toLowerCase(java.util.Locale.ROOT),0,0,-r,end,roof,r,WALL,50);
        if(version>=13) {
            // The spare course between wings may be shared. Routes and hatches win.
            for(int lane:new int[]{-r-1,r+1})
                out.box("backing",0,0,lane,end+1,roof,lane,WALL,49);
            out.box("backing",end+1,0,-r,end+1,roof,r,WALL,49);
            out.box("subfloor",1,-1,1-r,end-1,-1,r-1,WALL,49);
        }
        put(1,1,1-r,end-1,roof-1,r-1,AIR,51);
        put(1,0,1-r,end-1,0,r-1,FLOOR,52);
        put(0,0,-1,0,0,1,FLOOR,52);
        put(0,1,-1,0,3,1,AIR,54);
        for (int i=3;i<end;i+=8) {
            put(i,0,0,i,0,0,LIGHT,53);
            if(version>=13) {
                boolean blue=switch(family) {
                    case INFIRMARY,RESTROOM,SHOWERS,LAUNDRY -> true;
                    default -> false;
                };
                put(i,3,-r,i,3,-r,blue?BLUE_SOUTH:CAGE_SOUTH,60);
                put(i,3,r,i,3,r,blue?BLUE_NORTH:CAGE_NORTH,60);
            } else for (int j:new int[]{-r,r}) put(i,3,j,i,3,j,LIGHT,60);
        }
        switch (family) {
            case DOUBLE, ISOLATION, SPLIT, GALLERY -> cells(version>=5);
            case RADIAL -> radial();
            case DORM -> dormitory();
            case GUARD -> {
                fit(5,-3,Fixture.DESK,3);
                fit(11,-3,Fixture.STAFF,3);
                put(7,1,2,10,1,3,WOOD,65);
                put(4,2,-r,8,3,-r,GLASS,65);
            }
            case CHECKPOINT -> {
                put(2,1,-2,7,1,-2,TRIM,65);
                put(2,2,-2,6,3,-2,GLASS,66);
                put(4,1,2,7,2,2,BARS,65);
                if(version>=15) {
                    // Bolt the checkpoint screen into posts, retaining the central aisle.
                    for(int x:new int[]{3,8}) put(x,1,2,x,3,2,IRON,66);
                    put(4,3,2,7,3,2,TRIM,66);
                }
                if (out.connected()) {
                    put(3,6,-1,end-1,6,1,DECK,70);
                    for (int edge:new int[]{-2,2}) put(3,7,edge,end-1,8,edge,TRIM,71);
                    put(2,6,-2,2,8,2,TRIM,71);
                } else put(3,5,-r+1,6,5,r-1,DECK,65);
            }
            case KITCHEN -> {
                put(3,1,r-1,end-3,1,r-1,QUARTZ,65);
                fit(4,r-1,Fixture.SINK,0);
                fit(9,r-1,Fixture.STOVE,0);
                // Use the existing authorized furnace for cooking. The Cookery stove stays cold.
                if (version>=10) fit(7,r-1,Fixture.FURNACE,0);
                fit(14,r-1,Fixture.TABLE,0);
                fit(end-2,-3,Fixture.FOOD,3);
                put(end-1,1,1,end-1,4,4,WOOD,65);
            }
            case MESS -> {
                for (int i=5;i<=end-5;i+=7) for (int z:new int[]{-5,4}) {
                    fit(i,z,Fixture.TABLE,3);
                    put(i-2,1,z-1,i-2,1,z+1,bench,65);
                    put(i+2,1,z-1,i+2,1,z+1,bench,65);
                }
                fit(end-2,-r+2,Fixture.FOOD,3);
                balcony();
            }
            case RESTROOM -> {
                for (int i:new int[]{3,7}) {
                    put(i-1,1,1-r,i-1,3,-1,QUARTZ,65);
                    fit(i,1-r,Fixture.TOILET,2);
                }
                put(9,1,1-r,9,3,-1,QUARTZ,65);
                trough(3,8);
            }
            case SHOWERS -> {
                for (int i=4;i<end;i+=4) {
                    put(i,1,1-r,i,4,-2,QUARTZ,65);
                    put(i-1,0,-3,i-1,0,-3,TRIM,65);
                }
                put(2,1,2,4,1,2,WOOD,65);
                trough(6,end-2);
            }
            case JANITOR -> {
                fit(3,1-r,Fixture.SINK,2);
                fit(end-2,r-1,Fixture.SERVICE,0);
            }
            case LAUNDRY -> {
                trough(10,end-3);
                put(4,4,2-r,end-4,4,2-r,BARS,65);
                if(version>=15) {
                    // Wall returns give both ends of the drying rack a sturdy face.
                    for(int x:new int[]{3,end-3}) put(x,4,1-r,x,4,2-r,IRON,67);
                }
                for (int i=4;i<end-3;i+=3) put(i,2,2-r,i,3,2-r,WOOL,66);
                fit(5,-3,Fixture.TABLE,3);
                fit(end-2,-3,Fixture.LAUNDRY,3);
                balcony();
            }
            case MAINTENANCE -> {
                fit(5,1-r,Fixture.CRAFT,2);
                fit(9,1-r,Fixture.SMITH,2);
                put(end-5,1,1-r,end-5,roof-1,r-1,WALL,73);
                put(end-5,1,0,end-5,2,0,PANEL,74);
                fit(end-2,0,Fixture.SERVICE,3);
                put(end-1,3,0,end-1,3,0,LIGHT,70);
            }
            case ADMIN, ARCHIVE, LIBRARY -> {
                for (int x=6;x<end-3;x+=4) put(x,1,1-r,x,4,-2,BOOKS,65);
                if (family==Family.LIBRARY) {
                    fit(4,-3,Fixture.TABLE,3);
                    fit(end-3,2,Fixture.TABLE,3);
                } else {
                    fit(3,-3,Fixture.DESK,3);
                    fit(end-2,-3,Fixture.STAFF,3);
                    if (family==Family.ADMIN) fit(end-1,2,Fixture.BASIN,3);
                }
                balcony();
            }
            case INTAKE -> {
                put(8,1,1-r,8,1,-1,WOOD,65);
                put(11,1,1-r,end-3,3,2-r,BOOKS,65);
                for (int i=3;i<=6;i+=3) put(i,1,2-r,i,1,-2,WOOD,65);
                fit(10,-3,Fixture.DESK,3);
                balcony();
            }
            case INFIRMARY -> {
                for (int i=4;i<end-2;i+=4) {
                    if(version>=13) {
                        put(i,1,2-r,i+1,1,5-r,QUARTZ,65);
                        put(i,2,2-r,i+1,2,2-r,LINEN,66);
                        put(i,2,3-r,i+1,2,5-r,BLANKET,66);
                    } else put(i,1,2-r,i+1,1,5-r,WOOL,65);
                    put(i,1,1-r,i+1,2,1-r,QUARTZ,65);
                }
                fit(end-1,-3,Fixture.MEDICAL,3);
                fit(end-1,2,Fixture.BASIN,3);
                balcony();
            }
            case VISITATION -> {
                for (int i=5;i<end-2;i+=5) {
                    put(i-2,1,-1,i-2,1,1,WOOD,65);
                    put(i+2,1,-1,i+2,1,1,WOOD,65);
                    fit(i,0,Fixture.TABLE,3);
                }
                put(3,2,0,end-3,3,0,GLASS,66);
                if (out.connected()) {
                    put(0,0,-5,0,0,-3,FLOOR,52);
                    put(0,1,-5,0,3,-3,AIR,54);
                }
                balcony();
            }
            case FORGE, WORKSHOP, CLOTH -> {
                put(2,1,1-r,end-3,1,2-r,family==Family.CLOTH ? WOOL : TRIM,65);
                fit(5,2-r,family==Family.CLOTH ? Fixture.LOOM : family==Family.FORGE ? Fixture.FURNACE : Fixture.CRAFT,2);
                fit(10,2-r,family==Family.CLOTH ? Fixture.TABLE : Fixture.SMITH,2);
                if (family==Family.FORGE) fit(15,2-r,Fixture.ANVIL,2);
                fit(end-2,-4,Fixture.STAFF,3);
                balcony();
            }
            case CHAPEL -> {
                for (int i=5;i<end-7;i+=3) {
                    put(i,1,1-r,i,1,-2,bench,65);
                    put(i,1,2,i,1,r-5,bench,65);
                }
                put(end-5,1,2-r,end-1,1,r-2,QUARTZ,65);
                put(end-5,1,-1,end-5,1,1,STAIR_EAST,66);
                put(end-1,2,0,end-1,6,0,LIGHT,66);
                balcony();
            }
            case EXECUTION -> {
                put(7,1,1-r,7,5,r-4,GLASS,65);
                put(7,1,1,7,3,2,AIR,66);
                put(11,1,-3,16,1,2,DETAIL,65);
                put(11,1,-1,11,1,1,STAIR_EAST,66);
                put(4,1,-4,4,1,-2,TRIM,65);
                balcony();
            }
        }
        if (high) upperLevels();
        if (version>=5) housing();
        if (version>=10) activities();
        if(version>=12) groups();
        if (version>=11 && family==Family.KITCHEN) {
            switch(out.layout()) {
                case 0 -> put(3,3,r-1,7,3,r-1,IRON,83);
                case 1 -> put(6,1,2,12,1,3,QUARTZ,83);
                case 2 -> put(4,1,2-r,14,1,2-r,TRIM,83);
                case 3 -> put(15,2,r-1,17,3,r-1,WOOD,83);
                default -> put(2,2,1-r,7,3,1-r,AIR,84);
            }
        }
    }

    // Group stock on the rear wall above the working aisle.
    private void groups() {
        if(family==Family.KITCHEN) {
            if(!out.abandoned()) out.prop(9,r-1,Fixture.WOK,1);
            put(5,2,r-1,5,2,r-1,WOOD,85);
            out.prop(5,r-1,Fixture.RACK,2);
            if(out.maintained()) out.prop(6,r-1,Fixture.OIL,1);
            put(11,3,r-1,14,3,r-1,WOOD,85);
            if(!out.abandoned()) put(12,4,r-1,13,4,r-1,QUARTZ,86);
        }
        Material lining=switch(family) {
            case FORGE,WORKSHOP,MAINTENANCE -> IRON;
            case ARCHIVE,ADMIN,LIBRARY -> BOOKS;
            case GUARD,CHECKPOINT -> BARS;
            case INFIRMARY,LAUNDRY,CLOTH -> WOOL;
            default -> null;
        };
        if(lining==null) return;
        int length=out.abandoned()?1:out.maintained()?5:3;
        put(2,4,r-1,7,4,r-1,TRIM,85);
        put(2,5,r-1,1+length,5,r-1,lining,86);
        if(out.maintained()) put(7,5,r-1,7,5,r-1,QUARTZ,86);
    }

    // C10 fixed work faces and wayfinding. Keep stochastic infill out of these reservations.
    private void activities() {
        switch (family) {
            case DOUBLE, GALLERY, SPLIT, ISOLATION -> {
                // Recessed end plate, visible from the aisle above the rear turn.
                put(end,3,-2,end,4,2,family==Family.ISOLATION ? IRON : CELL_BRICK,82);
                put(end,3,0,end,3,0,GLASS,83);
            }
            case RADIAL -> {
                put(19,1,-2,21,1,-2,WOOD,82);
                put(20,1,1,20,1,1,BENCH,82);
            }
            case DORM -> {
                for (int x=4;x<end-3;x+=5)
                    put(x,version>=13?3:2,-6,x,3,-6,IRON,82);
            }
            case CHECKPOINT -> {
                put(2,1,1-r,6,1,1-r,WOOD,82);
                put(3,2,1-r,5,3,1-r,BOOKS,82);
                if(version>=15) put(5,1,3,7,1,3,BENCH,82);
                else put(6,1,2,8,1,2,BENCH,82);
            }
            case GUARD -> {
                put(6,1,1-r,9,3,1-r,IRON,82);
                put(6,2,1-r,9,2,1-r,TRIM,83);
                put(10,1,2,12,1,2,BENCH,82);
            }
            case ADMIN -> {
                put(2,1,-2,5,1,-2,WOOD,82);
                put(2,2,-2,2,3,-2,GLASS,82);
                put(5,2,-2,5,3,-2,GLASS,82);
                put(10,1,2,13,1,2,BENCH,82);
            }
            case KITCHEN -> {
                put(3,1,r-1,15,1,r-1,QUARTZ,82);
                put(8,4,r-2,10,4,r-1,IRON,82);
                put(9,5,r-1,9,roof-1,r-1,TRIM,82);
                put(2,1,1-r,7,3,1-r,WOOD,82);
                put(2,2,1-r,7,2,1-r,IRON,83);
            }
            case MESS -> {
                put(9,1,1-r,12,1,1-r,QUARTZ,82);
                put(2,1,1-r,5,2,1-r,WOOD,82);
            }
            case RESTROOM -> {
                put(5,1,1-r,5,3,-1,QUARTZ,82);
                if(version>=13) {
                    put(2,1,r,9,4,r,IRON,91);
                    put(3,2,r,8,3,r,MIRROR_NORTH,92);
                } else put(3,2,r,8,3,r,GLASS,82);
            }
            case SHOWERS -> {
                put(2,1,1-r,2,3,-2,WOOD,82);
                for (int i=4;i<end;i+=4) put(i-1,3,1-r,i-1,3,1-r,IRON,82);
            }
            case JANITOR -> {
                put(5,1,1-r,6,3,1-r,WOOD,82);
                put(2,1,r-1,3,1,r-1,TRIM,82);
            }
            case MAINTENANCE -> {
                put(4,1,1-r,10,1,1-r,IRON,82);
                put(4,3,1-r,10,3,1-r,TRIM,82);
            }
            case LAUNDRY -> {
                put(2,1,1-r,4,1,2-r,WOOD,82);
                put(12,1,-4,15,1,-3,QUARTZ,82);
                put(13,2,-4,14,2,-4,version>=13?LINEN:WOOL,82);
            }
            case INTAKE -> {
                put(8,2,1-r,8,3,-4,GLASS,82);
                put(8,2,-1,8,3,-1,GLASS,82);
                put(11,1,2,15,1,2,BENCH,82);
            }
            case INFIRMARY -> {
                put(11,1,2,17,1,2,QUARTZ,82);
                for (int i=4;i<end-2;i+=4) put(i-1,3,1-r,i-1,4,5-r,WOOL,82);
            }
            case VISITATION -> {
                // Open both ends of the divide. Each booth has one seat per side.
                for (int i=5;i<end-2;i+=5) {
                    put(i,1,-2,i,1,-2,BENCH,82);
                    put(i,1,2,i,1,2,BENCH,82);
                }
            }
            case FORGE -> {
                put(3,2,1-r,7,4,1-r,MASONRY,82);
                put(9,3,1-r,16,3,1-r,IRON,82);
            }
            case CLOTH -> {
                for (int i=4;i<=16;i+=4) {
                    put(i,2,1-r,i,4,1-r,WOOD,82);
                    put(i+1,2,1-r,i+2,3,1-r,WOOL,82);
                }
            }
            case WORKSHOP -> {
                put(3,3,1-r,14,3,1-r,WOOD,82);
                put(14,1,-4,17,2,-4,IRON,82);
            }
            case ARCHIVE -> {
                put(7,1,2,12,3,2,BOOKS,82);
                put(9,2,2,10,2,2,WOOD,83);
            }
            case LIBRARY -> {
                put(7,1,-4,7,1,-3,BENCH,82);
                put(12,1,2,16,1,2,BENCH,82);
            }
            case CHAPEL -> {
                put(end-3,2,-1,end-3,2,1,WOOD,82);
                put(end-3,3,0,end-3,3,0,BENCH,82);
            }
            case EXECUTION -> {
                put(4,1,2,4,1,4,BENCH,82);
                put(16,2,-3,16,4,-3,IRON,82);
                put(16,2,2,16,4,2,IRON,82);
                put(16,5,-3,16,5,2,IRON,82);
            }
        }
    }

    // Construction 4. The level-six dispatch walk remains continuous. Each
    // transverse flight branches through its inner parapet, with a full
    // turning square against the opposite wall before the next gallery.
    private void upperLevels() {
        switch (family) {
            case MESS, ARCHIVE, LIBRARY, FORGE, CHAPEL -> {}
            default -> { return; }
        }
        int rear=end-6;
        // Tie the upper deck to the roof with masonry piers and a slim
        // iron beam. Keep the supports outside the circulation lanes.
        for (int x:new int[]{6,rear-2}) {
            put(x,5,-r,x,roof-1,-r,MASONRY,72);
            put(x,5,r,x,roof-1,r,MASONRY,72);
            put(x,roof-1,1-r,x,roof-1,r-1,IRON,72);
            put(x,roof-1,0,x,roof-1,0,LIGHT,73);
        }
        climb(rear,6,-1);
        gallery(rear,12,-1);
        if (family==Family.CHAPEL) {
            climb(4,12,1);
            gallery(rear,18,1);
        }
        // A wider bay occupies the inside of the straight run. The three
        // outside lanes and both turning squares stay free of furniture.
        int edge=4-r;
        int last=rear-4;
        put(8,12,edge,last,12,edge+2,DECK,76);
        put(8,13,edge,last,14,edge,AIR,77);
        parapet(8,edge+3,last,edge+3,12);
        for (int x:new int[]{7,last+1}) parapet(x,edge,x,edge+3,12);
        switch (family) {
            case ARCHIVE, LIBRARY -> {
                // Continuous wall stacks and shorter end cases around the
                // reading bay. A return counter sits by the public entrance.
                put(2,13,-r,rear+1,15,-r,BOOKS,74);
                for (int x:new int[]{8,last}) put(x,13,edge+1,x,15,edge+2,BOOKS,78);
                put(10,13,edge+2,last-2,13,edge+2,BENCH,78);
                if (family==Family.LIBRARY) {
                    put(5,1,2,5,1,5,WOOD,74);
                    put(6,1,5,8,1,5,BOOKS,74);
                    put(end-5,1,1,end-5,1,3,BENCH,74);
                }
            }
            case MESS -> put(9,13,edge+2,last-1,13,edge+2,BENCH,78);
            case FORGE -> {
                // Inspection glazing and an unpowered extraction hood over
                // the furnace row. No extra station or storage entitlement.
                put(8,14,edge+3,last,15,edge+3,GLASS,78);
                put(3,5,1-r,7,5,3-r,TRIM,74);
                if(version>=13) {
                    // Dogleg behind the three-lane gallery, inside the backed wall.
                    put(5,6,1-r,5,10,1-r,IRON,91);
                    put(5,10,-r,5,roof-1,-r,IRON,91);
                    for(int at:new int[]{7,9}) put(5,at,1-r,5,at,1-r,DETAIL,92);
                } else put(5,6,1-r,5,11,1-r,IRON,74);
                for (int x:new int[]{12,17}) put(x,2,1-r,x,4,1-r,TRIM,74);
            }
            case CHAPEL -> {
                put(8,13,edge+2,last,13,edge+2,BENCH,78);
                // Pale columns flank the raised end, clear of its steps.
                for (int z:new int[]{-4,4}) {
                    put(end-3,2,z,end-3,roof-1,z,QUARTZ,74);
                    put(end-3,18,z,end-3,19,z,LIGHT,75);
                }
                put(end-3,roof-2,-4,end-3,roof-2,4,QUARTZ,74);
            }
            default -> throw new IllegalStateException("Missing gallery for "+family);
        }
    }

    private void gallery(int rear,int y,int side) {
        int lane=side*(r-2);
        put(2,y,lane-1,rear+1,y,lane+1,DECK,73);
        parapet(2,lane-2*side,rear+1,lane-2*side,y);
        for (int x:new int[]{1,rear+2}) {
            parapet(x,lane-1,x,lane+1,y);
            put(x,y+1,lane,x,y+1,lane,LIGHT,75);
        }
        for (int x=5;x<rear;x+=8) put(x,y+4,side*r,x,y+4,side*r,LIGHT,75);
    }

    private void parapet(int x,int z,int x1,int z1,int floor) {
        put(x,floor,z,x1,floor+1,z1,TRIM,74);
        put(x,floor+2,z,x1,floor+2,z1,GLASS,75);
    }

    private void climb(int x,int base,int direction) {
        climb(x,base,direction,r-4);
    }

    private void climb(int x,int base,int direction,int edgeOffset) {
        int start=-direction*edgeOffset;
        for (int i=0;i<6;i++) {
            int z=start+i*direction, y=base+i+1;
            put(x-1,y-1,z,x+1,y-1,z,MASONRY,79);
            put(x-1,y,z,x+1,y,z,direction<0 ? STAIR_NORTH : STAIR_SOUTH,80);
            put(x-1,y+1,z,x+1,y+3,z,AIR,81);
            for (int edge:new int[]{x-2,x+2}) put(edge,y-1,z,edge,y+2,z,TRIM,79);
        }
        // One straight landing from the top tread through the upper guard.
        int landing=start+6*direction;
        int low=Math.min(landing,-start), high=Math.max(landing,-start);
        put(x-1,base+6,low,x+1,base+6,high,DECK,79);
        put(x-1,base+7,low,x+1,base+9,high,AIR,81);
        for (int edge:new int[]{x-2,x+2}) parapet(edge,low,edge,high,base+6);
    }

    private void trough(int start,int stop) {
        put(start,1,r-1,stop,1,r-1,QUARTZ,65);
        for (int i=start+1;i<stop;i+=2) put(i,1,r-1,i,1,r-1,TROUGH,66);
    }
    private void balcony() {
        int lane=r-2;
        flight(lane,6);
        put(9,6,lane-1,end-2,6,lane+1,DECK,70);
        put(9,7,lane-2,end-2,8,lane-2,TRIM,71);
        put(end-1,6,lane-1,end-1,8,lane+1,TRIM,71);
        put(end-1,7,lane,end-1,7,lane,LIGHT,72);
    }
    private void flight(int lane,int rise) {
        for (int i=1;i<=rise;i++) {
            put(i+2,1,lane-1,i+2,i,lane+1,DETAIL,68);
            put(i+2,i,lane-1,i+2,i,lane+1,STAIR_EAST,69);
            int side=lane>0 ? lane-2 : lane+2;
            put(i+2,i,side,i+2,i+1,side,TRIM,70);
        }
    }

    private void cells(boolean finished) {
        boolean alone=family==Family.ISOLATION;
        for (int side:new int[]{-1,1}) {
            if (alone && side<0) continue;
            int front=side*(r-8);
            int rise=family==Family.GALLERY ? 6 : family==Family.SPLIT && side==1 ? 3 : 0;
            int lane=front-2*side;
            if (rise!=0) {
                flight(lane,rise);
                if (finished) outerGuard(front,rise);
                put(rise+3,rise,lane-1,end-1,rise,lane+1,DECK,70);
                put(rise+3,rise+1,lane-2*side,end-1,rise+2,lane-2*side,TRIM,71);
            }
            // Leave three clear columns and a rear wall for the return
            // passage. Terminate the split deck before its lower turn.
            if (out.connected() && rise==3) {
                put(end-5,rise,lane-1,end-5,rise+2,lane+1,TRIM,76);
                put(end-4,rise,lane-2,end-1,rise+2,lane+1,AIR,77);
            }
            for (int i=rise==0 ? 5 : rise+6;i<(out.connected()?end-7:end-3);i+=6) {
                cell(i,side,rise,front,alone,finished);
                if (finished && family==Family.GALLERY) {
                    // The two new rows share partitions with the original
                    // row. Count every bay without rerolling caches or seeds.
                    for (int extra:new int[]{0,12}) {
                        out.reserveBay();
                        cell(i,side,extra,front,false,true);
                    }
                }
                out.bay(i+1,front+2*side,rise);
            }
        }
    }

    private void cell(int i,int side,int rise,int front,boolean alone,boolean finished) {
        int rear=side*(r-1);
        int lo=Math.min(front,rear),hi=Math.max(front,rear);
        put(i-3,rise,lo,i+3,rise,hi,FLOOR,72);
        if (!finished || family!=Family.GALLERY || rise==12)
            put(i-3,rise+6,lo,i+3,rise+6,hi,DETAIL,72);
        for (int wall:new int[]{i-3,i+3}) put(wall,rise+1,lo,wall,rise+5,hi,WALL,72);
        put(i-2,rise+1,front,i+2,rise+5,front,alone ? WALL : BARS,73);
        put(i-1,rise+1,front,i,rise+3,front,AIR,74);
        if (version>=10) {
            if(version<13) put(i-2,rise+2,rear,i-2,rise+2,rear,WOOD,82);
            if (!alone) put(i+2,rise+1,rear,i+2,rise+1,rear,BENCH,82);
            if (family==Family.SPLIT) put(i+2,rise+2,rear,i+2,rise+3,rear,BOOKS,82);
            if (family==Family.GALLERY) put(i,rise+4,front,i,rise+4,front,TRIM,82);
        }
        if(version>=13) cot(i-2,rise+1,rear,0,-side,alone);
        else put(i-2,rise+1,Math.min(rear,rear-2*side),i-2,rise+1,Math.max(rear,rear-2*side),WOOL,75);
        put(i,rise+5,rear,i,rise+5,rear,LIGHT,75);
        if(version>=11) {
            if(alone) put(i+1,rise+2,front,i+1,rise+2,front,IRON,84);
            else if(out.layout()==1) put(i+1,rise+1,rear,i+1,rise+2,rear,WOOD,84);
            else put(i,rise+1,rear,i+1,rise+1,rear,BENCH,84);
        }
        if (alone) {
            fit(i+2,rear,Fixture.TOILET,0);
            fit(i+2,rear-3,Fixture.BASIN,3);
        }
        if (finished) {
            put(i-2,rise+4,front,i+2,rise+5,front,CELL_BRICK,76);
            put(i-1,rise+4,front,i,rise+4,front,IRON,77);
            put(i+2,rise+3,rear,i+2,rise+3,rear,BENCH,76);
            if (alone) {
                // Deep reveal, with an eye-level observation slit beside it.
                put(i+1,rise+2,front,i+1,rise+2,front,GLASS,76);
                for (int jamb:new int[]{i-2,i+1})
                    put(jamb,rise+1,front+1,jamb,rise+4,front+1,CELL_BRICK,76);
                put(i-1,rise+4,front+1,i,rise+4,front+1,LIGHT,77);
            }
        }
    }

    private void radial() {
        for (int x:new int[]{8,29}) for (int z:new int[]{-17,6}) {
            put(x,1,z,x+5,6,z+11,WALL,65);
            put(x+1,1,z+1,x+4,5,z+10,AIR,66);
            // Both north and south arms open to the cross-aisle. Keep the
            // southwest entrance clear of the first flight and its landing.
            int entry=x==8 && z>0 ? x+2 : x+1;
            put(entry,1,z<0 ? z+11 : z,x+3,3,z<0 ? z+11 : z,AIR,67);
            if(version>=13) cot(x+1,1,z+3,0,1,false);
            else put(x+1,1,z+3,x+1,1,z+5,WOOL,68);
            out.bay(x+3,z+6,0);
        }
        put(17,1,-3,23,6,3,TRIM,65);
        put(18,1,-2,22,5,2,AIR,66);
        put(17,1,-1,17,3,1,AIR,67);
        for (int pane:new int[]{-3,3}) put(18,2,pane,22,4,pane,GLASS,66);
        put(23,2,-2,23,4,2,GLASS,66);
        flight(6,6);
        put(9,6,5,27,6,7,DECK,70);
        put(9,7,4,27,8,4,TRIM,71);
        put(9,7,8,27,8,8,TRIM,71);
        put(28,7,5,28,8,7,TRIM,71);
    }

    private void housing() {
        switch (family) {
            case GALLERY -> {
                // The outer three lanes serve every cell. Bridges meet the
                // middle and upper walks between the two opposing flights.
                for (int side:new int[]{-1,1}) {
                    int lane=6*side;
                    put(9,12,lane-1,39,12,lane+1,DECK,73);
                    parapet(9,4*side,39,4*side,12);
                    parapet(8,lane-1,8,lane+1,12);
                    for (int y:new int[]{6,12}) parapet(34,8*side,39,8*side,y);
                    for (int x:new int[]{9,21,33}) {
                        put(x,1,8*side,x,18,8*side,CELL_BRICK,77);
                        for (int y:new int[]{3,9,15}) put(x,y,8*side,x,y,8*side,LIGHT,78);
                    }
                    for (int x:new int[]{8,34}) put(x,18,8*side,x,roof-1,8*side,IRON,76);
                }
                climb(35,6,-1,4);
                climb(12,6,1,4);
                // The low rail ends at X8 and the transverse stair casing starts at X10.
                // Only fill the missing sill below the rail, outside the three deck lanes.
                if (version>=9) put(9,6,-4,9,6,-4,TRIM,74);
                bridge(23,6);
                bridge(23,12);
                for (int x:new int[]{8,34}) {
                    put(x,roof-1,-8,x,roof-1,8,IRON,76);
                    put(x,roof-1,-1,x,roof-1,1,LIGHT,77);
                }
            }
            case RADIAL -> {
                // Carry the two inspection walks over the central glass
                // booth. The ground-level sightlines stay open beneath them.
                flight(-6,6);
                for (int edge:new int[]{-8,8}) outerGuard(edge,6);
                put(9,6,-7,27,6,-5,DECK,70);
                for (int z:new int[]{-4,-8}) parapet(9,z,27,z,6);
                parapet(28,-7,28,-5,6);
                bridge(20,6);
                for (int x:new int[]{17,23}) for (int z:new int[]{-3,3})
                    put(x,1,z,x,6,z,CELL_BRICK,73);
            }
            case SPLIT -> parapet(25,4,27,4,3);
            case DORM -> {
                // Small shared reading areas between the bunks and the
                // washing wall, clear of the long aisle and the rear turn.
                for (int x:new int[]{6,16,24}) {
                    put(x-1,1,-11,x+1,3,-11,BOOKS,72);
                    put(x-1,1,-9,x+1,1,-9,BENCH,72);
                    put(x-1,4,-11,x+1,4,-11,CELL_BRICK,72);
                    put(x,4,-11,x,4,-11,LIGHT,73);
                }
            }
            default -> {} // The other housing styles use the common cell finishes.
        }
    }

    // Keep the outside edge guarded until the first cell wall or deck.
    private void outerGuard(int z,int rise) {
        for (int i=1;i<=rise;i++) parapet(i+2,z,i+2,z,i);
    }

    private void bridge(int x,int y) {
        put(x-1,y,-4,x+1,y,4,DECK,78);
        put(x-1,y+1,-4,x+1,y+3,4,AIR,79);
        for (int edge:new int[]{x-2,x+2}) {
            put(edge,y,-4,edge,y+1,4,IRON,78);
            put(edge,y+2,-4,edge,y+2,4,GLASS,79);
            put(edge,y,0,edge,y,0,LIGHT,79);
        }
    }

    private boolean restPlaced;

    private void cot(int x,int y,int z,int dx,int dz,boolean bare) {
        // One usable lower berth per communal wing. No block entities on the
        // repeated upper bunks. A bed's facing runs from foot toward head.
        if(!bare && y==1 && !restPlaced) {
            restPlaced=true;
            int turn=dx>0?3:dz>0?0:2;
            var head=(out.abandoned()?BAG_HEAD_NORTH:BED_HEAD_NORTH).rotated(turn);
            var foot=(out.abandoned()?BAG_FOOT_NORTH:BED_FOOT_NORTH).rotated(turn);
            put(x,y,z,x,y,z,head,93);
            put(x+dx,y,z+dz,x+dx,y,z+dz,foot,93);
            put(x+2*dx,y,z+2*dz,x+2*dx,y,z+2*dz,BENCH,79);
            return;
        }
        put(x,y,Math.min(z,z+2*dz),x+2*dx,y,Math.max(z,z+2*dz),COT,79);
        put(x,y+1,z,x,y+1,z,LINEN,80);
        if(!bare && (!out.abandoned() || Math.floorMod(x+y+z,3)==0))
            put(x+dx,y+1,Math.min(z+dz,z+2*dz),x+2*dx,y+1,Math.max(z+dz,z+2*dz),BLANKET,80);
    }

    private void dormitory() {
        for (int x=4;x<end-3;x+=5) for (int side:new int[]{-1,1}) {
            int z=side*6;
            for (int i:new int[]{1,4}) {
                if(version>=13) cot(x,i,z,1,0,false);
                else put(x,i,z,x+2,i,z,WOOL,66);
            }
            if(version<13) put(x,1,z,x,5,z,WOOD,67);
            if(version>=15) {
                // The lower head cannot share a post. Carry the upper bunk from behind.
                put(x,1,z+side,x,5,z+side,WOOD,67);
                put(x,3,Math.min(z,z+side),x,3,Math.max(z,z+side),IRON,78);
                put(x+1,3,z,x+2,3,z,TRIM,78);
            }
            put(x+3,1,z,x+3,5,z,WOOD,67);
            out.bay(x+1,z-side,0);
        }
        trough(3,end-(out.connected()?5:3));
    }
}
