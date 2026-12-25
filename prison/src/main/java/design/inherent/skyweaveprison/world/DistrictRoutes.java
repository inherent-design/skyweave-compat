/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.Material.*;

/** Construction 3. Each pair of regions derives a single edge from its
 * lower corner and axis. Ground links and keep-outs precede optional climbs. */
final class DistrictRoutes {
    private final long seed;
    private final RoutePolicy policy;
    private final CourtNetwork.Builder out;
    private final List<MainIslands.Main> anchors;
    private final List<Link> links=new ArrayList<>();

    private record Link(int x,int z,int endX,int endZ) {
        boolean touches(int left,int north,int right,int south) {
            return Math.min(x,endX)<=right && Math.max(x,endX)>=left
                    && Math.min(z,endZ)<=south && Math.max(z,endZ)>=north;
        }
    }
    record Edge(int x,int z,boolean alongX,int rise,int side) {}

    DistrictRoutes(long seed,RoutePolicy policy,CourtNetwork.Builder out,List<MainIslands.Main> anchors) {
        this.seed=seed;
        this.policy=policy;
        this.out=out;
        this.anchors=anchors;
    }

    static Edge edge(long seed,RoutePolicy policy,int x,int z,boolean alongX) {
        var rng=new SplittableRandom(seed ^ (x*0x9e3779b97f4a7c15L) ^ (z*0x632be59bd9b4e019L)
                ^ (alongX ? 0x42b717a50ea354abL : 0x71c949b43ae0d1c5L));
        int across=128+rng.nextInt(-policy.spread(),policy.spread()+1);
        int rise=rng.nextInt(100)<policy.raised() ? (rng.nextBoolean() ? 6 : 12) : 0;
        return new Edge(x+(alongX ? 0 : across),z+(alongX ? across : 0),alongX,rise,rng.nextBoolean()?1:-1);
    }

    void build() {
        int x=out.x,z=out.z;
        var edges=List.of(edge(seed,policy,x,z,true),edge(seed,policy,x+256,z,true),
                edge(seed,policy,x,z,false),edge(seed,policy,x,z+256,false));
        for (var e:edges) {
            // Both halves share a level, three-wide path even when no detour fits.
            if (e.alongX) {
                out.route(e.x==x ? x-3 : x+258,e.z,x+128,e.z);
                out.route(x+128,e.z,x+128,z+128);
            } else {
                out.route(e.x,e.z==z ? z-3 : z+258,e.x,z+128);
                out.route(e.x,z+128,x+128,z+128);
            }
        }
        for (int i=0;i<anchors.size();i++) {
            var a=anchors.get(i);
            int ax=a.blockX(),az=a.blockZ();
            int rx=(ax>>8)<<8,rz=(az>>8)<<8;
            var spine=edge(seed,policy,rx,az-rz<128 ? rz : rz+256,false);
            link(ax,az,spine.x,az);
            for (int j=i+1;j<anchors.size();j++) {
                var b=anchors.get(j);
                if (Math.hypot(a.projectedX()-b.projectedX(),a.projectedZ()-b.projectedZ())>out.reach)
                    continue;
                // Choose either monotone elbow. Neither ordering increases the
                // Manhattan length or depends on which district loads first.
                if (((seed^a.key().seed()^Long.rotateLeft(b.key().seed(),17))&1)==0) {
                    link(ax,az,b.blockX(),az);
                    link(b.blockX(),az,b.blockX(),b.blockZ());
                } else {
                    link(ax,az,ax,b.blockZ());
                    link(ax,b.blockZ(),b.blockX(),b.blockZ());
                }
            }
        }
        for (var e:edges) if (e.rise!=0) {
            if (fits(e,e.side)) {
                transfer(e,e.side);
                if (paired(e) && fits(e,-e.side)) {
                    transfer(new Edge(e.x,e.z,e.alongX,18-e.rise,-e.side),-e.side);
                    crossing(e,e.rise==6 ? e.side : -e.side);
                }
            } else if (fits(e,-e.side)) transfer(e,-e.side);
        }
    }

    private void link(int x,int z,int endX,int endZ) {
        var link=new Link(x,z,endX,endZ);
        // Retain even the opposite half of a route near an edge until both
        // flights have been checked. The regional halo includes that allowance.
        if (!link.touches(out.x-32,out.z-32,out.x+287,out.z+287)) return;
        links.add(link);
        out.route(x,z,endX,endZ);
    }

    private boolean fits(Edge e,int side) {
        // The full pair of flights must miss every rotated court reservation,
        // every node shortcut and every feeder. The central hub is >=88 away.
        for (var a:anchors) if (Math.abs(a.blockX()-e.x)<=out.keepout && Math.abs(a.blockZ()-e.z)<=out.keepout) return false;
        int x=e.alongX ? e.x : e.x-side*11, z=e.alongX ? e.z+side*11 : e.z;
        int width=e.alongX ? 30 : 5,depth=e.alongX ? 5 : 30;
        for (var link:links) if (link.touches(x-width,z-depth,x+width,z+depth)) return false;
        return true;
    }

    private boolean paired(Edge e) {
        int chance=policy.paired().orElse(0);
        if (chance==0) return false;
        // Both districts roll from the same signed aperture. Never consume a
        // draw from the border, flight, room or island streams.
        long key=((long)e.x<<32)^Integer.toUnsignedLong(e.z);
        return new SplittableRandom(seed^key^(e.alongX ? 0x525b107fL : 0xd241503eL)).nextInt(100)<chance;
    }

    // Local +Z points to the lower gallery. Both three-wide landings
    // intersect the flat part of a gallery, ten or more blocks from its stairs.
    private void crossing(Edge e,int lowerSide) {
        out.crossings.add(new CourtNetwork.Crossing(e.x,e.z,e.alongX,lowerSide));
        out.ox=e.x;
        out.oz=e.z;
        out.turns=(e.alongX ? 0 : 1)+(lowerSide>0 ? 0 : 2);
        out.box("junction_foot",-1,6,9,1,6,9,TRIM,50);
        out.box("junction_door",-1,7,9,1,9,9,AIR,51);
        for (int i=1;i<=6;i++) {
            int v=9-i,y=6+i;
            out.box("junction_shell",-2,y-1,v,2,y+4,v,WALL,46);
            out.box("junction_riser",-1,y,v,1,y,v,STAIR_NORTH,50);
            out.box("junction_head",-1,y+1,v,1,y+3,v,AIR,51);
            if (i==3) for (int u:new int[]{-2,2})
                out.box("junction_lamp",u,y+2,v,u,y+2,v,LIGHT,52);
        }
        out.box("junction_soffit",-2,11,-9,2,11,-3,TRIM,47);
        out.box("junction_span",-2,12,-9,2,16,2,WALL,46);
        out.box("junction_deck",-1,12,-9,1,12,2,DECK,50);
        out.box("junction_walk",-1,13,-9,1,15,2,AIR,51);
        // A sealed light well lets walkers see the traffic above or below.
        // Keep the original trunk and both side galleries open end to end.
        out.box("well_frame",-2,4,-2,2,11,2,TRIM,47);
        out.box("well_air",-1,5,-1,1,11,1,AIR,49);
        out.box("well_ceiling",-1,4,-1,1,4,1,GLASS,52);
        out.box("well_floor",-1,12,-1,1,12,1,GLASS,52);
        for (int u:new int[]{-2,2}) {
            out.box("well_light",u,8,0,u,8,0,LIGHT,52);
            out.box("span_light",u,14,-6,u,14,-6,LIGHT,52);
        }
    }

    private void transfer(Edge e,int side) {
        out.ox=e.x;
        out.oz=e.z;
        out.turns=e.alongX ? 0 : 1;
        int v=side*11;
        for (int dir:new int[]{-1,1}) {
            int at=dir*24;
            int lo=Math.min(0,v),hi=Math.max(0,v);
            out.box("transfer_turn",at-2,0,lo-2,at+2,4,hi+2,WALL,10);
            out.box("transfer_landing",at-1,0,lo-1,at+1,0,hi+1,FLOOR,30);
            out.box("transfer_clear",at-1,1,lo-1,at+1,3,hi+1,AIR,30);
            out.box("transfer_lamp",at,0,v,at,0,v,LIGHT,35);
            for (int rise=1;rise<=e.rise;rise++) {
                int u=dir*(23-rise);
                out.box("transfer_shell",u,rise-1,v-2,u,rise+4,v+2,WALL,40);
                out.box("transfer_step",u,rise,v-1,u,rise,v+1,dir<0 ? STAIR_EAST : STAIR_WEST,41);
                out.box("transfer_head",u,rise+1,v-1,u,rise+3,v+1,AIR,42);
                if (rise%4==0) out.box("transfer_light",u,rise+2,v-2,u,rise+2,v-2,LIGHT,43);
            }
        }
        int end=22-e.rise;
        out.box("transfer_tube",-end,e.rise,v-2,end,e.rise+4,v+2,WALL,40);
        out.box("transfer_floor",-end,e.rise,v-1,end,e.rise,v+1,DETAIL,41);
        out.box("transfer_upper",-end,e.rise+1,v-1,end,e.rise+3,v+1,AIR,42);
        for (int i=-end+2;i<=end;i+=out.interval)
            out.box("transfer_guide",i,e.rise,v,i,e.rise,v,LIGHT,43);
    }
}
