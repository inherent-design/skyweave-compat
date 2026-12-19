package design.inherent.skyweaveprison.world;

import java.util.*;
import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.Material.*;

/**
 * Version-one spatial arrangement. Chunk emission and saved profile ownership are separate.
 * Every district mixes dense circulation and monumental enclosure; there is no theme classifier.
 */
public final class PrisonSpatialPlanner {
    public static final int DISTRICT = 256;
    public static final int FLOOR_Y = 16;
    public enum Axis { X, Z }
    public enum Side { NORTH, EAST, SOUTH, WEST }

    /** Shared geometric plane, independent of which district asks for it. */
    public record Edge(Axis axis, int plane, int center, int floorY, int width, int height) {}
    public record Boundary(Side side, Edge edge) {}
    public record Dimensions(int clearWidth, int clearHeight, int clearDepth) {}
    public record Result(PrisonSpatialPlan structure, Dimensions hall, int quarterTurns, List<Boundary> boundaries,
                         Map<String,PrisonSpatialPlan.Point> anchors) {
        public Result { boundaries=List.copyOf(boundaries); anchors=Map.copyOf(anchors); }
    }

    private final long seed;
    private final int revision;
    public PrisonSpatialPlanner(long seed) { this(seed,1); }
    public PrisonSpatialPlanner(long seed,int revision) {
        if (revision<1 || revision>2) throw new IllegalArgumentException("Unsupported spatial layout revision");
        this.seed=seed;this.revision=revision;
    }

    public Result plan(int districtX,int districtZ) {
        long worldX=(long)districtX*DISTRICT, worldZ=(long)districtZ*DISTRICT;
        if (worldX < -30_000_000 || worldX+DISTRICT > 30_000_000
                || worldZ < -30_000_000 || worldZ+DISTRICT > 30_000_000)
            throw new IllegalArgumentException("Spatial prototype requires a complete native-bound district");
        return build(districtX,districtZ,(int)worldX,(int)worldZ);
    }

    /**
     * A local plan also serves partially visible districts at the native world edge. Only the
     * requested native chunk is translated/emitted; no out-of-world template bounds are needed.
     */
    public Result planLocal(int districtX,int districtZ) {
        if (districtX < -117188 || districtX > 117187 || districtZ < -117188 || districtZ > 117187)
            throw new IllegalArgumentException("Spatial district is outside the native world");
        return build(districtX,districtZ,0,0);
    }

    private Result build(int districtX,int districtZ,int x,int z) {
        int turns=choice(districtX,districtZ,0x726f74617465L,4);
        var b=new Builder(x,z,turns);
        int width=65+16*choice(districtX,districtZ,0x617468L,3);
        int depth=65+16*choice(districtX,districtZ,0x61746aL,3);
        int height=97+16*choice(districtX,districtZ,0x61746cL,3);
        int left=160-width/2, right=left+width, north=128-depth/2, south=north+depth;

        // A sparse volume contract, not a dense template or a fill-then-excavate world edit.
        b.box("hall_shell",left-13,12,north-13,right+13,17+height+5,south+13,WALL,10);
        b.box("hall_void",left,17,north,right,17+height,south,AIR,20);
        b.box("dense_shell",16,12,48,89,64,209,WALL,10);
        b.box("cell_block_void",42,17,56,85,47,101,AIR,20);

        for (int floor : new int[]{16,32,48}) {
            b.path(floor,32,64,32,112,64,112,64,176,40,176,40,192);
            for (int cellZ : new int[]{72,88,104}) {
                b.box("cell",18,floor+1,cellZ-3,29,floor+7,cellZ+4,AIR,20);
                b.path(floor,24,cellZ,32,cellZ);
                for (int dz : new int[]{-2,2})
                    b.box("front",29,floor+1,cellZ+dz,31,floor+6,cellZ+dz+1,DETAIL,30);
            }
            for (int cellZ : new int[]{128,144,160}) {
                b.box("cell",69,floor+1,cellZ-3,83,floor+7,cellZ+4,AIR,20);
                b.path(floor,64,cellZ,76,cellZ);
            }
        }
        // Meet the side of a step; a square landing over its preceding tread removes headroom.
        b.path(16,32,80,61,80);
        b.path(32,32,96,61,96);
        b.stair(64,80,16,32);
        b.path(48,67,112,left+2,112);

        // Gallery circuits and an offset high branch retain human-scale circulation in a tall void.
        b.path(48,left+2,north+2,right-3,north+2,right-3,south-3,left+2,south-3,left+2,north+2);
        b.path(48,left+2,128,right-3,128);
        b.path(96,left+2,north+2,right-3,north+2,right-3,south-3);
        b.path(96,160,north+2,160,128);
        int stairX=right+6, stairZ=north+8;
        b.path(48,right-3,stairZ,stairX-3,stairZ);
        b.stair(stairX,stairZ,48,48);
        b.path(96,stairX-3,stairZ+48,right-3,stairZ+48);

        // Repeated niches and full-height ribs make the huge enclosure readable at walking scale.
        for (int floor=16; floor+6<17+height; floor+=16) for (int at=north+8; at<south-4; at+=16) {
            b.box("niche",left-3,floor+1,at-2,left,floor+6,at+3,AIR,20);
            b.box("niche",right,floor+1,at-2,right+3,floor+6,at+3,AIR,20);
            b.box("wall_light",left-1,floor+5,at,left,floor+6,at+1,LIGHT,80);
            b.box("wall_light",right,floor+5,at,right+1,floor+6,at+1,LIGHT,80);
        }
        for (int at : new int[]{north+5,south-8}) {
            b.box("rib",left+5,17,at,left+8,17+height,at+3,DETAIL,30);
            b.box("rib",right-8,17,at,right-5,17+height,at+3,DETAIL,30);
        }

        b.path(16,32,112,128,112,128,128);
        if (revision==2) {
            b.inhabitedBlock();
            if (choice(districtX,districtZ,0x6465746f7572L,2)==0)
                b.path(48,40,176,40,192,56,192,56,160,80,160,80,176,104,176,104,144,128,144,128,128);
            else b.path(48,40,176,40,192,96,192,96,160,112,160,112,128,128,128);
            b.path(80,stairX-3,stairZ+32,right-3,stairZ+32,160,stairZ+32,160,128);
        }
        // Internal composition rotates independently; shared world-facing interfaces do not.
        b.core=false;
        var borders=List.of(
                boundary(Side.NORTH,districtX,districtZ,x,z),
                boundary(Side.EAST,districtX+1,districtZ,x+DISTRICT,z),
                boundary(Side.SOUTH,districtX,districtZ+1,x,z+DISTRICT),
                boundary(Side.WEST,districtX,districtZ,x,z));
        for (var boundary : borders) {
            int along=boundary.edge.center-(boundary.edge.axis==Axis.X?z:x);
            switch (boundary.side) {
                case NORTH -> b.path(FLOOR_Y,along,0,along,128,128,128);
                case SOUTH -> b.path(FLOOR_Y,along,255,along,128,128,128);
                case WEST -> b.path(FLOOR_Y,0,along,128,along,128,128);
                case EAST -> b.path(FLOOR_Y,255,along,128,along,128,128);
            }
        }
        var anchors=new TreeMap<String,PrisonSpatialPlan.Point>();
        anchors.put("dense_lower",b.point(64,16,80));
        anchors.put("dense_middle",b.point(64,32,96));
        anchors.put("dense_upper",b.point(64,48,112));
        anchors.put("hall_ground",b.point(160,16,128));
        anchors.put("hall_bridge",b.point(160,48,128));
        anchors.put("hall_high",b.point(right-3,96,stairZ+48));
        anchors.put("hall_stair_lower",b.point(stairX,48,stairZ));
        anchors.put("hall_stair_upper",b.point(stairX,96,stairZ+48));
        if (revision==2) {
            anchors.put("cell_west_lower",b.point(48,16,62));
            anchors.put("cell_west_upper",b.point(48,32,62));
            anchors.put("cell_east_upper",b.point(79,32,95));
            anchors.put("cell_gallery_upper",b.point(70,32,73));
            anchors.put("interstitial_turn",b.point(40,48,192));
            anchors.put("hall_middle",b.point(160,80,128));
        }
        return new Result(b.build(),new Dimensions(turns%2==0?width:depth,height,turns%2==0?depth:width),turns,borders,anchors);
    }

    private Boundary boundary(Side side,int edgeX,int edgeZ,int planeX,int planeZ) {
        boolean vertical=side==Side.EAST || side==Side.WEST;
        int offset=48+16*choice(edgeX,edgeZ,vertical?0x7865646765L:0x7a65646765L,11);
        return new Boundary(side,new Edge(vertical?Axis.X:Axis.Z,vertical?planeX:planeZ,
                (vertical?planeZ:planeX)+offset,FLOOR_Y,3,4));
    }
    private int choice(int x,int z,long salt,int count) {
        long value=seed ^ salt ^ (long)x*0x632be59bd9b4e019L ^ (long)z*0x9e3779b97f4a7c15L;
        value=(value^(value>>>30))*0xbf58476d1ce4e5b9L;
        value=(value^(value>>>27))*0x94d049bb133111ebL;
        return (int)Math.floorMod(value^(value>>>31),count);
    }

    private static final class Builder {
        private final int x,z,turns;
        private boolean core=true;
        private final List<PrisonSpatialPlan.Volume> volumes=new ArrayList<>();
        Builder(int x,int z,int turns) { this.x=x; this.z=z; this.turns=turns; }
        PrisonSpatialPlan.Point point(int x,int y,int z) {
            for (int i=0;i<turns;i++) { int next=255-z; z=x; x=next; }
            return new PrisonSpatialPlan.Point(this.x+x,y,this.z+z);
        }
        void box(String name,int x1,int y1,int z1,int x2,int y2,int z2,PrisonSpatialPlan.Material material,int priority) {
            if (core) material=material.rotated(turns);
            if (core) for (int i=0;i<turns;i++) {
                int nextMin=256-z2,nextMax=256-z1; z1=x1; z2=x2; x1=nextMin; x2=nextMax;
            }
            volumes.add(new PrisonSpatialPlan.Volume(name+"_"+volumes.size(),
                    new PrisonSpatialPlan.Box(x+x1,y1,z+z1,x+x2,y2,z+z2),material,priority));
        }
        // Intersect route envelopes with their owning district; shared apertures continue in the peer.
        void routeBox(String name,int x1,int y1,int z1,int x2,int y2,int z2,PrisonSpatialPlan.Material material,int priority) {
            box(name,Math.max(0,x1),y1,Math.max(0,z1),Math.min(DISTRICT,x2),y2,Math.min(DISTRICT,z2),material,priority);
        }
        void path(int floor,int... points) {
            if (points.length<4 || points.length%2!=0) throw new IllegalArgumentException("Path needs axial segments");
            for (int i=2;i<points.length;i+=2) {
                int ax=points[i-2],az=points[i-1],bx=points[i],bz=points[i+1];
                if (ax!=bx && az!=bz) throw new IllegalArgumentException("Diagonal structural route");
                int minX=Math.min(ax,bx),maxX=Math.max(ax,bx),minZ=Math.min(az,bz),maxZ=Math.max(az,bz);
                routeBox("tube",minX-3,floor-1,minZ-3,maxX+4,floor+6,maxZ+4,WALL,10);
                routeBox("route_floor",minX-1,floor,minZ-1,maxX+2,floor+1,maxZ+2,FLOOR,50);
                routeBox("route_clear",minX-1,floor+1,minZ-1,maxX+2,floor+5,maxZ+2,AIR,40);
                int length=Math.max(maxX-minX,maxZ-minZ);
                for (int at=0;at<=length;at+=16) {
                    int lightX=ax==bx?ax:minX+at,lightZ=az==bz?az:minZ+at;
                    if (lightX>=4 && lightX<=251 && lightZ>=4 && lightZ<=251)
                        box("route_light",lightX,floor+5,lightZ,lightX+1,floor+6,lightZ+1,LIGHT,80);
                }
            }
        }
        void stair(int x,int z,int floor,int rise) {
            for (int i=0;i<=rise;i++) {
                box("stair_shell",x-3,floor+i-1,z+i-2,x+4,floor+i+6,z+i+3,WALL,10);
                // Reserve the flight's exact treads and clearance before general floor bands.
                // A crossing corridor may meet it, but cannot put a ceiling over its last rise.
                box("stair_floor",x-1,floor+i,z+i,x+2,floor+i+1,z+i+1,STAIR_SOUTH,70);
                box("stair_clear",x-1,floor+i+1,z+i,x+2,floor+i+5,z+i+1,AIR,60);
                if (i%8==0) box("stair_light",x+2,floor+i+2,z+i,x+3,floor+i+3,z+i+1,LIGHT,80);
            }
        }
        void inhabitedBlock() {
            for (int floor : new int[]{16,32}) {
                box("cell_west_band",42,floor+1,56,54,floor+12,101,WALL,22);
                box("cell_east_band",73,floor+1,56,85,floor+12,101,WALL,22);
                box("cell_west_deck",42,floor,56,54,floor+1,101,FLOOR,50);
                box("cell_east_deck",73,floor,56,85,floor+1,101,FLOOR,50);
                for (int at : new int[]{62,73,84,95}) {
                    box("cell_west_room",43,floor+1,at-4,52,floor+8,at+5,AIR,24);
                    box("cell_east_room",75,floor+1,at-4,84,floor+8,at+5,AIR,24);
                    box("cell_west_door",52,floor+1,at-1,55,floor+5,at+2,AIR,26);
                    box("cell_east_door",72,floor+1,at-1,76,floor+5,at+2,AIR,26);
                    box("cell_west_threshold",52,floor,at-1,56,floor+1,at+2,FLOOR,50);
                    box("cell_east_threshold",71,floor,at-1,76,floor+1,at+2,FLOOR,50);
                    for (int dz : new int[]{-2,2}) {
                        box("cell_west_front",53,floor+1,at+dz,54,floor+8,at+dz+1,DETAIL,30);
                        box("cell_east_front",73,floor+1,at+dz,74,floor+8,at+dz+1,DETAIL,30);
                    }
                    box("cell_west_light",42,floor+5,at,43,floor+6,at+1,LIGHT,80);
                    box("cell_east_light",84,floor+5,at,85,floor+6,at+1,LIGHT,80);
                }
                path(floor,56,98,56,58,70,58,70,98);
                path(floor,56,73,70,73);
                path(floor,32,73,56,73);
            }
        }
        PrisonSpatialPlan build() {
            return new PrisonSpatialPlan(new PrisonSpatialPlan.Box(x,0,z,x+DISTRICT,192,z+DISTRICT),volumes);
        }
    }
}
