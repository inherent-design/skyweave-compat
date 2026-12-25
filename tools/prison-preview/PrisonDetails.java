/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import java.util.*;
import static design.inherent.skyweaveprison.world.PrisonPieces.*;
import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.*;

/** C10 overlay. Coordinates are district-clipped, half-open world boxes. No loot seeds. */
public final class PrisonDetails {
    private PrisonDetails() {}
    public record Detail(String id,String parentId,String kind,String role,Bounds bounds,Integer facing,
                         List<String> controls) {}
    public record Overlay(int version,List<CourtNetwork.Layers> budgets,List<Detail> items) {}

    public static Overlay describe(CourtNetwork.District district,List<Piece> pieces,int offset,int x,int z) {
        if (offset!=32) throw new IllegalArgumentException("Expected court profile offset 32");
        var items=new ArrayList<Detail>();
        var plan=district.structure();
        for (var v:plan.volumes()) {
            String name=v.id().substring(0,v.id().lastIndexOf('_'));
            boolean station=v.material()==Material.FITTING;
            boolean detail=name.startsWith("detail/");
            boolean hatch=name.startsWith("hatch/");
            boolean seat=name.startsWith("seating/");
            if (!station && !detail && !hatch && !seat) continue;
            var b=v.box();
            var bounds=new Bounds(x*256+b.minX(),offset+b.minY(),z*256+b.minZ(),
                    x*256+b.maxX(),offset+b.maxY(),z*256+b.maxZ());
            String parent=null;
            for (var room:pieces) {
                if (!room.kind().equals("room")) continue;
                var r=room.bounds();
                if (bounds.maxX()<=r.minX() || bounds.minX()>=r.maxX()
                        || bounds.maxY()<=r.minY() || bounds.minY()>=r.maxY()
                        || bounds.maxZ()<=r.minZ() || bounds.minZ()>=r.maxZ()) continue;
                if (hatch && !room.family().equals("kitchen")) continue;
                parent=room.id();
                break;
            }
            String role=name;
            Integer facing=null;
            var keys=new ArrayList<String>();
            if (station) {
                var f=Objects.requireNonNull(plan.fittings().get(new Point(b.minX(),b.minY(),b.minZ())));
                role=f.fixture().name().toLowerCase(Locale.ROOT);
                facing=f.facing();
                if (name.startsWith("extra/")) {
                    keys.add("shape.dressing.furniture_percent");
                    keys.add("shape.dressing.extra_fittings");
                    keys.add("shape.dressing.variant");
                }
            } else if (seat) {
                keys.add("shape.dressing.furniture_percent");
                keys.add("shape.dressing.variant");
            } else if (detail) {
                keys.add("shape.dressing.detail_percent");
                keys.add("shape.dressing.detail_blocks");
                keys.add("shape.dressing.variant");
                if (v.material()==Material.LIGHT) keys.add("shape.dressing.lamps");
            }
            String id=role+"/"+bounds.minX()+"/"+bounds.minY()+"/"+bounds.minZ();
            items.add(new Detail(id,parent,station?"fitting":hatch?"opening":seat?"seating":"detail",role,bounds,facing,List.copyOf(keys)));
        }
        items.sort(Comparator.comparing(Detail::id));
        return new Overlay(1,district.layers(),List.copyOf(items));
    }
}
