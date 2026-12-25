package design.inherent.skyweaveprison.world;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** File-only prototype reader. This tool is excluded from the runtime module. */
public final class PrisonSpatialPlanExport {
    private PrisonSpatialPlanExport() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 4 && args.length != 5) throw new IllegalArgumentException("Expected seed districtX districtZ fresh-output-directory [layout-revision]");
        long seed=Long.parseLong(args[0]);int x=Integer.parseInt(args[1]),z=Integer.parseInt(args[2]);
        int revision=args.length==5?Integer.parseInt(args[4]):1;
        var result=new PrisonSpatialPlanner(seed,revision).plan(x,z);
        var output=Path.of(args[3]);
        Files.createDirectory(output); // Refuse reuse; a partial output remains inspectable after failure.
        StringBuilder json=new StringBuilder("{\"schema\":1,\"scope\":\"pure_spatial_plan\",\"seed\":")
                .append(seed).append(",\"districtX\":").append(x).append(",\"districtZ\":").append(z)
                .append(",\"layoutRevision\":").append(revision)
                .append(",\"quarterTurns\":").append(result.quarterTurns())
                .append(",\"clearHall\":[").append(result.hall().clearWidth()).append(',')
                .append(result.hall().clearHeight()).append(',').append(result.hall().clearDepth()).append("],\"volumes\":[");
        boolean first=true;
        for (var volume : result.structure().volumes()) {
            if (!first) json.append(',');first=false;
            var b=volume.box();
            json.append("{\"id\":\"").append(volume.id()).append("\",\"material\":\"").append(volume.material())
                    .append("\",\"priority\":").append(volume.priority()).append(",\"bounds\":[")
                    .append(b.minX()).append(',').append(b.minY()).append(',').append(b.minZ()).append(',')
                    .append(b.maxX()).append(',').append(b.maxY()).append(',').append(b.maxZ()).append("]}");
        }
        json.append("],\"boundaries\":[");first=true;
        for (var boundary : result.boundaries()) {
            if (!first) json.append(',');first=false;var e=boundary.edge();
            json.append("{\"side\":\"").append(boundary.side()).append("\",\"axis\":\"").append(e.axis())
                    .append("\",\"plane\":").append(e.plane()).append(",\"center\":").append(e.center())
                    .append(",\"floorY\":").append(e.floorY()).append(",\"width\":").append(e.width())
                    .append(",\"height\":").append(e.height()).append('}');
        }
        json.append("],\"anchors\":{");first=true;
        for (var entry : new java.util.TreeMap<>(result.anchors()).entrySet()) {
            if (!first) json.append(',');first=false;var p=entry.getValue();
            json.append('"').append(entry.getKey()).append("\":[").append(p.x()).append(',').append(p.y()).append(',').append(p.z()).append(']');
        }
        json.append("}}\n");
        Files.writeString(output.resolve("plan.json"),json,StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW);
        var image=new BufferedImage(1080,1220,BufferedImage.TYPE_INT_RGB);
        var g=image.createGraphics();g.setColor(new Color(0x101820));g.fillRect(0,0,1080,1220);
        g.setFont(new Font(Font.SANS_SERIF,Font.BOLD,17));g.setColor(Color.WHITE);
        g.drawString("Prison spatial prototype — generated geometry, not a game capture",20,25);
        g.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,13));
        g.drawString("Seed "+seed+"; district "+x+", "+z+"; enclosed hall "+result.hall().clearWidth()+" × "+result.hall().clearHeight()+" × "+result.hall().clearDepth(),20,46);
        for (int i=0;i<3;i++) {
            int floor=new int[]{16,48,96}[i],left=20+(i%2)*530,top=84+(i/2)*566;
            g.setColor(Color.WHITE);g.drawString("Floor "+floor+" — walls, usable floor, and reserved routes",left,top-9);
            floor(result.structure(),g,left,top,floor);
        }
        int left=550,top=650;g.setColor(Color.WHITE);g.drawString("Vertical section — local Z 128; Y 0–191",left,top-9);
        var plan=result.structure();var bounds=plan.bounds();
        for (int xx=0;xx<256;xx++) for (int y=0;y<192;y++) {
            g.setColor(color(plan.materialAt(bounds.minX()+xx,y,bounds.minZ()+128)));
            g.fillRect(left+xx*2,top+(191-y)*2,2,2);
        }
        g.setColor(new Color(0xd9e4e9));
        g.drawString("Dark gray: structure · pale: reserved air · amber: route floor · blue-gray: other supporting floor",20,1202);
        g.dispose();
        if (!ImageIO.write(image,"png",output.resolve("sections.png").toFile())) throw new IllegalStateException("PNG writer unavailable");
        System.out.println("Exported plan.json and sections.png to "+output);
    }

    private static void floor(PrisonSpatialPlan plan,Graphics2D g,int left,int top,int y) {
        var bounds=plan.bounds();
        for (int xx=0;xx<256;xx++) for (int zz=0;zz<256;zz++) {
            int x=bounds.minX()+xx,z=bounds.minZ()+zz;
            var body=plan.materialAt(x,y+1,z);var support=plan.materialAt(x,y,z);
            var color=body.solid()?color(body):support.solid()?(support==PrisonSpatialPlan.Material.FLOOR
                    ?new Color(0xf4b65c):new Color(0x819ba5)):color(body);
            g.setColor(color);g.fillRect(left+xx*2,top+zz*2,2,2);
        }
        g.setColor(new Color(0xb8c7cc));g.drawString("North ↑ · view covers local Z 0–255",left,top+528);
    }
    private static Color color(PrisonSpatialPlan.Material material) {
        return switch(material) {
            case UNOWNED -> new Color(0x18232c);
            case AIR -> new Color(0xe3ebee);
            case WALL -> new Color(0x44505a);
            case FLOOR,STAIR_NORTH,STAIR_EAST,STAIR_SOUTH,STAIR_WEST -> new Color(0xf4b65c);
            case RAIL_NORTH, RAIL_EAST, RAIL_SOUTH, RAIL_WEST, DETAIL, TRIM, DECK, SKY, QUARTZ, GLASS, BARS, CROSS_BARS, WOOL, BOOKS, WOOD, TROUGH, PANEL, FITTING -> new Color(0x718a98);
            case MASONRY -> new Color(0x879484);
            case IRON -> new Color(0x546271);
            case CELL_BRICK -> new Color(0x848582);
            case BENCH -> new Color(0xa87948);
            case MIRROR_NORTH,MIRROR_EAST,MIRROR_SOUTH,MIRROR_WEST -> new Color(0x82b3ca);
            case BED_HEAD_NORTH,BED_HEAD_EAST,BED_HEAD_SOUTH,BED_HEAD_WEST,
                    BED_FOOT_NORTH,BED_FOOT_EAST,BED_FOOT_SOUTH,BED_FOOT_WEST,
                    BAG_HEAD_NORTH,BAG_HEAD_EAST,BAG_HEAD_SOUTH,BAG_HEAD_WEST,
                    BAG_FOOT_NORTH,BAG_FOOT_EAST,BAG_FOOT_SOUTH,BAG_FOOT_WEST,
                    COT,LINEN,BLANKET,ENAMEL -> new Color(0xbcbdbb);
            case BLUE_NORTH,BLUE_EAST,BLUE_SOUTH,BLUE_WEST -> new Color(0x6abaff);
            case LIGHT, EXIT,CAGE_NORTH,CAGE_EAST,CAGE_SOUTH,CAGE_WEST -> new Color(0xfff0af);
        };
    }
}
