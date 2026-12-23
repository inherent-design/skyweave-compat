/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import java.util.List;
import java.util.SplittableRandom;

import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.Material.*;

/** A vertical branch behind the court entrance. The horizontal through routes
 * stay at ground level, including both axes through the projected center. */
final class NodeStairs {
    private NodeStairs() {}

    static int rise(long seed,CourtPolicy.NodeLevels policy,MainIslands.Main main,List<MainIslands.Main> anchors) {
        int roll=new SplittableRandom(seed ^ main.key().seed() ^ 0x4d7c1a9f61826b03L).nextInt(100);
        int rise=roll<policy.upper() ? 48 : roll<policy.upper()+policy.middle() ? 24 : 0;
        // Each endpoint can spend half the spare walking distance on stairs.
        // The center line takes 46 blocks for one return and 88 for two.
        // Beyond 240, even a diagonal elbow has room for both full towers.
        // This radius fits inside the shared halo for every clipped chamber.
        for (var other:anchors) {
            if (rise==0) break;
            if (main==other) continue;
            double d=Math.hypot(main.projectedX()-other.projectedX(),main.projectedZ()-other.projectedZ());
            if (d>240) continue;
            int elbow=Math.abs(main.blockX()-other.blockX())+Math.abs(main.blockZ()-other.blockZ());
            double budget=(2*d+64-elbow)/2;
            if (d<56 || budget<46) return 0;
            if (budget<88) rise=24;
        }
        return rise;
    }

    static void build(CourtNetwork.Builder b,int rise) {
        // Three-wide central and perimeter passages bypass the lower flight
        // even if a ground feeder runs lengthwise under a stair lane.
        b.box("hall",-10,0,-21,10,5,5,WALL,15);
        b.box("hall_floor",-9,0,-20,9,0,4,FLOOR,20);
        b.box("hall_air",-9,1,-20,9,3,4,AIR,20);
        b.box("shaft",-6,4,-18,6,rise+6,4,CELL_BRICK,52);
        for (int s:new int[]{-1,1}) {
            b.box("base",4*s-2,1,-14,4*s+2,3,-3,CELL_BRICK,52);
            for (int z:new int[]{-13,-8,-4}) b.box("light",2*s,2,z,2*s,2,z,LIGHT,54);
            b.box("entry_trim",s*2,1,-3,s*2,3,-3,TRIM,55);
        }
        b.box("ascent",3,0,-2,5,0,-2,LIGHT,56);
        for (int y=0;y<rise;y+=24) {
            for (int i=1;i<=12;i++) {
                flight(b,4,y+i,-2-i,true);
                flight(b,-4,y+12+i,-15+i,false);
            }
            landing(b,y+12,-17,-15);
            landing(b,y+24,-2,y+24==rise ? 3 : 1);
        }
        // A white, two-sided recess faces the final landing. Leave the
        // operator arrival and all four neighboring exit approaches clear.
        for (int x:new int[]{-2,2}) {
            b.box("white_pier",x,rise+1,3,x,rise+4,3,QUARTZ,61);
            b.box("exit_light",x,rise+3,3,x,rise+3,3,LIGHT,62);
        }
        b.box("lintel",-2,rise+4,3,2,rise+4,3,QUARTZ,61);
        b.box("threshold",-1,rise,-1,1,rise,1,QUARTZ,61);
    }

    private static void flight(CourtNetwork.Builder b,int x,int y,int z,boolean north) {
        b.box("node_step",x-1,y,z,x+1,y,z,north?STAIR_NORTH:STAIR_SOUTH,57);
        b.box("node_clear",x-1,y+1,z,x+1,y+5,z,AIR,58);
        if (y%4==0) b.box("node_lamp",x,y+5,z,x,y+5,z,LIGHT,59);
    }

    private static void landing(CourtNetwork.Builder b,int y,int north,int south) {
        b.box("turn",-5,y,north,5,y,south,MASONRY,57);
        b.box("turn_air",-5,y+1,north,5,y+5,south,AIR,58);
        for (int x:new int[]{-4,0,4}) b.box("turn_lamp",x,y,north+1,x,y,north+1,LIGHT,59);
    }
}
