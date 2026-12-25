package design.inherent.skyweaveprison.world;

import java.util.Locale;
import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.*;

/** Room envelopes use inclusive local block ends. Only the primary port is reported. */
public final class CourtInspection {
    private CourtInspection() {}

    static String describe(CourtNetwork.District district,long seed,RoomPolicy policy,int x,int y,int z) {
        for (var socket:district.complexes()) {
            int u=x-socket.main().blockX(),v=z-socket.main().blockZ();
            for (int i=0;i<socket.turns();i++) {int tmp=u; u=v; v=-tmp;}
            int radius=socket.radius();
            v-=20+radius;
            if (Math.abs(u)>radius+60 || Math.abs(v)>80) continue;
            int side=u<0 ? -1 : 1;
            String local="Court facing "+RoomDirectory.heading(socket)+" ("+(90*socket.turns())+"°)";
            int depth=Math.abs(u)-radius-socket.doorDepth();
            for (var room:socket.program(seed,policy)) {
                var f=room.family();
                int half=f.width/2,feet=49+room.floor();
                if (side!=room.side() || depth < -2 || depth>=f.depth || y<feet-1 || y>=feet+f.height-1
                        || Math.abs(v-room.center())>half) continue;
                var wing=new HousingSurvey.Wing("",socket,side,room.floor());
                Point a=wing.point(0,-1,room.center()-half),b=wing.point(f.depth-1,f.height-2,room.center()+half);
                Point door=wing.point(0,0,room.center());
                return local+"\n  "+(side<0 ? "right, mirrored" : "left")+"\n  "+RoomDirectory.label(f)
                        +"\n  Bounds  "+Math.min(a.x(),b.x())+" "+(feet-1)+" "+Math.min(a.z(),b.z())+" through "
                        +Math.max(a.x(),b.x())+" "+(feet+f.height-2)+" "+Math.max(a.z(),b.z())
                        +"\n  Main door  "+door.x()+" "+feet+" "+door.z()+"\n  floor Y"+(feet-1);
            }
            if (Math.abs(u)<=radius && Math.abs(v)<=radius && y>=48 && y<48+socket.height())
                return local+"\n  courtyard "+(radius*2+1)+" × "+socket.height()+" × "+(radius*2+1);
        }
        return "Passage or unassigned space";
    }

    static String nearby(PrisonSpatialPlan plan,int x,int y,int z) {
        // Pick the closest walkable support without promoting a decoration to a floor.
        for (int d:new int[]{0,-1,1,-2,2}) {
            int floor=y-1-32+d;
            var material=plan.materialAt(x&255,floor,z&255);
            if (!plan.standable(new Point(x&255,floor,z&255))) continue;
            switch (material) {
                case FLOOR,DETAIL,DECK,LIGHT,MASONRY,IRON,WOOD,STAIR_EAST,STAIR_WEST,STAIR_NORTH,STAIR_SOUTH -> {
                    int feet=floor+33;
                    String range=material.name().startsWith("STAIR_") ? (feet-0.5)+"–"+feet : Integer.toString(feet);
                    return "Y"+range+" ("+material.name().toLowerCase(Locale.ROOT)+")";
                }
                default -> {}
            }
        }
        return "unavailable";
    }
}
