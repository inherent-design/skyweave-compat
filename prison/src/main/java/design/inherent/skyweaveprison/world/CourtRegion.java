/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import java.util.SplittableRandom;
import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.Material.*;

/** One bounded field sample per anchor, independent of the requesting district. */
public record CourtRegion(int cellX,int cellZ,String character,int height,int cadence) {
    public static CourtRegion sample(long seed,int x,int z,int pitch) {
        return sample(seed,x,z,pitch,12);
    }

    public static CourtRegion sample(long seed,int x,int z,int pitch,int version) {
        int ax=Math.floorDiv(x,pitch),az=Math.floorDiv(z,pitch),cx=ax,cz=az;
        double best=Double.POSITIVE_INFINITY;
        for(int u=ax-1;u<=ax+1;u++) for(int v=az-1;v<=az+1;v++) {
            var random=new SplittableRandom(seed ^ u*0x94d049bb133111ebL ^ v*0x369dea0f31a53f85L);
            double dx=x-(u+.3+.4*random.nextDouble())*pitch;
            double dz=z-(v+.3+.4*random.nextDouble())*pitch;
            double distance=dx*dx+dz*dz;
            if(distance<best) { best=distance; cx=u; cz=v; }
        }
        int rhythm=(int)Math.min(3,Math.sqrt(best)*4/pitch);
        return switch(Math.floorMod(cx+2*cz+(int)(seed^(seed>>>32)),4)) {
            case 0 -> new CourtRegion(cx,cz,"housing",65,5+rhythm);
            case 1 -> new CourtRegion(cx,cz,"institution",129,17+rhythm);
            case 2 -> new CourtRegion(cx,cz,"abyss",version>=14?449:153,31+rhythm);
            default -> new CourtRegion(cx,cz,"machinery",27,6+rhythm);
        };
    }

    // Stay above the two walking decks and inside the already reserved shell.
    void build(CourtNetwork.Builder b,int r,int h) {
        for(int y=17;y<h-5;y+=cadence) {
            for(int s:new int[]{-1,1}) {
                int edge=s*(r-1);
                switch(character) {
                    case "housing" -> {
                        b.box("tier",1-r,y,edge,r-1,y+3,edge,CELL_BRICK,33);
                        b.box("tier_slots",2-r,y+2,edge,r-2,y+2,edge,GLASS,34);
                        for(int x=3-r;x<r-1;x+=5) {
                            b.box("mullion",x,y+1,edge,x,y+3,edge,IRON,35);
                            b.box("slot_light",x+1,y+2,edge,x+1,y+2,edge,LIGHT,36);
                        }
                        int ledge=s*(r-2);
                        b.box("balcony",1-r,y,ledge,r-1,y,ledge,DECK,37);
                    }
                    case "institution" -> {
                        int lo=s<0?1-r:r-4;
                        b.box("loggia",lo,y,1-r,lo+3,y+1,r-1,QUARTZ,31);
                        b.box("band",lo,y+2,1-r,lo+3,y+2,r-1,TRIM,32);
                        for(int z=3-r;z<r;z+=8)
                            b.box("loggia_light",lo,y,z,lo+3,y,z,LIGHT,33);
                    }
                    case "abyss" -> {
                        b.box("shaft_duct",edge,y,1-r,edge,y+3,r-1,IRON,34);
                        int at=s*(r-6);
                        int cable=b.braced ? -4+2*s : -4;
                        if(b.braced) b.box("saddle",at,y-1,-6,at,y-1,-2,IRON,35);
                        b.box("hanger",at,b.braced?y-1:y,cable,at,h-3,cable,TRIM,33);
                        b.box("signal",at,y,cable,at,y+1,cable,LIGHT,36);
                    }
                    default -> {
                        int u=s*(r-3);
                        b.box("riser_pipe",u,2,7,u,h-3,8,IRON,33);
                        b.box("sleeve",u-1,y,6,u+1,y+1,9,TRIM,34);
                    }
                }
            }
            if(character.equals("abyss")) {
                if(b.expanded) { b.gantry(r-2,y,-4); continue; }
                b.box("gantry",1-r,y,-5,r-1,y,-4,DECK,32);
                b.box("rail",1-r,y+1,-5,r-1,y+1,-5,BARS,32);
            }
        }
        if(character.equals("institution")) for(int x:new int[]{6-r,r-6})
            for(int z:new int[]{6-r,r-6})
                b.box("pier",x-1,1,z-1,x+1,h-3,z+1,MASONRY,28);
        if(character.equals("machinery")) for(int z=1-r;z<r;z+=5) {
            b.box("duct",1-r,h-7,z,r-1,h-5,z+1,IRON,31);
            b.box("duct_strip",1-r,h-8,z,r-1,h-8,z,TRIM,32);
        }
    }
}
