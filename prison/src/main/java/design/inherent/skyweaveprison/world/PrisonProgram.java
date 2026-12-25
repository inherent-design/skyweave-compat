/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import java.util.*;
import static design.inherent.skyweaveprison.world.PrisonPieces.Bounds;

/** Construction 11–17 metadata. Full envelopes, clipped equipment, no rolls or inventory data. */
public final class PrisonProgram {
    private PrisonProgram() {}
    public record Room(String parentId,String family,String condition,int layout,Bounds bounds,
                       String rulePath,int score,int maxTier,String pool) {}
    public record Equipment(String parentId,String role,String purpose) {}
    public record Overlay(int version,Map<String,Room> rooms,Map<String,Equipment> equipment) {}

    public static Overlay describe(CourtNetwork.District district,long seed,CourtPolicy policy,int offset,int x,int z) {
        if((policy.version() < 11 || policy.version() > 17) || offset!=32) throw new IllegalArgumentException("Expected C11–17, offset 32");
        var program=policy.shape().orElseThrow().program();
        var rooms=new TreeMap<String,Room>();
        int left=Math.multiplyExact(x,256), top=Math.multiplyExact(z,256);
        for(var socket:district.complexes()) {
            var key=socket.main().key();
            String main="main/"+key.cellX()+"/"+key.cellZ()+"/"+key.seed();
            for(var r:socket.program(seed,policy.rooms().orElseThrow())) {
                var frame=new HousingSurvey.Wing("",socket,r.side(),r.floor());
                String family=RoomProgram.id(r.family());
                int c=r.center(),half=r.family().width/2,end=r.family().depth-1;
                var state=program.resolve(seed^key.seed(),r);
                var body=Bounds.between(frame.point(0,-1,c-half),frame.point(end,r.family().height-2,c+half),offset);
                String id=main+"/room/"+r.side()+"/"+r.floor()+"/"+c+"/"+family;
                String wing=state.attachment();
                boolean show=intersects(body,left,top);
                if(!wing.isEmpty()) {
                    int h=wing.equals("exercise")?Math.min(12,r.family().height-1):wing.equals("lift")?10:6;
                    var b=Bounds.between(frame.point(end,-1,c-4),frame.point(end+8,h-1,c+4),offset);
                    if(intersects(b,left,top)) {
                        rooms.put(id+"/"+wing,entry(id,wing,state,b,program));
                        show=true;
                    }
                }
                if(show) rooms.put(id,entry(main,family,state,body,program));
            }
        }
        var equipment=new TreeMap<String,Equipment>();
        district.structure().fittings().forEach((p,f)->{
            int px=p.x()+left,py=p.y()+offset,pz=p.z()+top;
            String role=f.fixture().name().toLowerCase(Locale.ROOT);
            String purpose=f.shulker()?"shulker":f.pot()?"pot":f.chest()?"chest":f.fixture().cache()?"barrel":f.fixture().workstation()?"workstation":"scenery";
            for(var entry:rooms.entrySet()) {
                var b=entry.getValue().bounds();
                if(px>=b.minX() && px<b.maxX() && py>=b.minY() && py<b.maxY() && pz>=b.minZ() && pz<b.maxZ()) {
                    equipment.put(role+"/"+px+"/"+py+"/"+pz,new Equipment(entry.getKey(),role,purpose));
                    return;
                }
            }
            throw new IllegalStateException("Unclaimed fitting "+p);
        });
        return new Overlay(1,Collections.unmodifiableMap(rooms),Collections.unmodifiableMap(equipment));
    }
    private static boolean intersects(Bounds b,int x,int z) {
        return b.minX()<x+256 && b.maxX()>x && b.minZ()<z+256 && b.maxZ()>z;
    }
    private static Room entry(String parent,String family,RoomProgram.State state,Bounds b,RoomProgram p) {
        var r=p.rooms().get(family);
        return new Room(parent,family,state.condition(),state.layout(),b,
                "shape.dressing.program.rooms."+family,r.score(),r.top(),r.pool());
    }
}
