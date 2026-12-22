package design.inherent.skyweavecompat.wayfinder;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

/** Native shapes and bounded upward placement in the targeted column. */
public final class WayfinderGeometry {
    public record Footprint(int minX, int minZ, int maxX, int maxZ) {
        public int chunks() { return (maxX-minX+1)*(maxZ-minZ+1); }
    }
    private record Body(double halfX, double halfZ, double height) {
        static Body of(Entity entity) {
            var box = entity.getBoundingBox();
            return new Body(box.getXsize()/2,box.getZsize()/2,box.getYsize());
        }
        boolean valid() {
            return Double.isFinite(halfX) && Double.isFinite(halfZ) && Double.isFinite(height)
                    && halfX > 0 && halfZ > 0 && height > 0 && halfX <= 30000000 && halfZ <= 30000000;
        }
    }
    private WayfinderGeometry() {}
    private static boolean fitsWithinCell(double half) { return half + 1e-5 < .5; }
    /** Include Minecraft's one-block collision-neighbor margin, without acquiring more than four chunks. */
    public static Footprint footprint(Entity entity, BlockPos target) {
        var body = Body.of(entity); if (!body.valid()) return null;
        double minX = fitsWithinCell(body.halfX) ? target.getX()+1e-5 : target.getX()+.5-body.halfX;
        double maxX = fitsWithinCell(body.halfX) ? target.getX()+1-1e-5 : target.getX()+.5+body.halfX;
        double minZ = fitsWithinCell(body.halfZ) ? target.getZ()+1e-5 : target.getZ()+.5-body.halfZ;
        double maxZ = fitsWithinCell(body.halfZ) ? target.getZ()+1-1e-5 : target.getZ()+.5+body.halfZ;
        int lowX = Math.floorDiv(net.minecraft.util.Mth.floor(minX-1e-7)-1,16);
        int highX = Math.floorDiv(net.minecraft.util.Mth.floor(maxX+1e-7)+1,16);
        int lowZ = Math.floorDiv(net.minecraft.util.Mth.floor(minZ-1e-7)-1,16);
        int highZ = Math.floorDiv(net.minecraft.util.Mth.floor(maxZ+1e-7)+1,16);
        if ((long)(highX-lowX+1)*(highZ-lowZ+1) > 4) return null;
        return new Footprint(lowX,lowZ,highX,highZ);
    }
    /** Constant-time union along a monotonic ray, retaining the existing four-chunk lease bound. */
    public static Footprint footprint(Entity entity,SightRay ray,SightRay.Interval interval) {
        if(interval==null)return null;
        var a=ray.at(Math.nextUp(interval.enter()));var b=ray.at(Math.nextDown(interval.exit()));
        var first=footprint(entity,BlockPos.containing(a.x(),a.y(),a.z()));
        var last=footprint(entity,BlockPos.containing(b.x(),b.y(),b.z()));
        if(first==null || last==null)return null;
        var union=new Footprint(Math.min(first.minX,last.minX),Math.min(first.minZ,last.minZ),
                Math.max(first.maxX,last.maxX),Math.max(first.maxZ,last.maxZ));
        return (long)(union.maxX-union.minX+1)*(union.maxZ-union.minZ+1)<=4?union:null;
    }
    private static double centre(double observed, int cell, double half) {
        return fitsWithinCell(half) ? Math.clamp(observed,cell+half+1e-5,cell+1-half-1e-5) : cell+.5;
    }
    public static boolean blocked(BlockState state, List<String> exclusions) {
        for (String entry : exclusions) {
            if (entry.startsWith("#")) {
                var id = ResourceLocation.tryParse(entry.substring(1));
                if (id != null && state.is(TagKey.create(Registries.BLOCK, id))) return true;
            } else {
                var id = ResourceLocation.tryParse(entry);
                if (id != null && net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(id).map(state::is).orElse(false)) return true;
            }
        }
        return false;
    }
    public static BlockHitResult hit(Level level, Entity player, SightRay ray, SightRay.Cursor cursor, List<String> exclusions) {
        var position = new BlockPos(cursor.x(), cursor.y(), cursor.z());
        var state = level.getBlockState(position);
        var start = ray.at(Math.max(0,cursor.distance() - 1e-6));
        var end = ray.at(Math.min(cursor.end(),cursor.cellExit() + 1e-6));
        Vec3 from = new Vec3(start.x(),start.y(),start.z()), to = new Vec3(end.x(),end.y(),end.z());
        var shape = state.getCollisionShape(level,position,net.minecraft.world.phys.shapes.CollisionContext.of(player));
        if (blocked(state,exclusions) || !state.getFluidState().isEmpty())
            shape = net.minecraft.world.phys.shapes.Shapes.block();
        return shape.clip(from,to,position);
    }
    public static BlockHitResult surface(Level level, Entity player, SightRay ray, BlockPos target, double end) {
        var shape = level.getBlockState(target).getCollisionShape(level,target,net.minecraft.world.phys.shapes.CollisionContext.of(player));
        var pieces = shape.toAabbs();
        if (pieces.isEmpty() || pieces.size() > 512) return null;
        var local = new Vec3(ray.x()-target.getX(),ray.y()-target.getY(),ray.z()-target.getZ());
        if (pieces.stream().anyMatch(box -> box.contains(local))) return null;
        var endpoint = ray.at(end);
        // VoxelShape.clip samples 0.001 along its segment for "inside". A world-length
        // ray can put that sample inside a distant target even when its origin is outside.
        return AABB.clip(pieces,new Vec3(ray.x(),ray.y(),ray.z()),new Vec3(endpoint.x(),endpoint.y(),endpoint.z()),target);
    }
    public static Vec3 landing(Level level, Entity player, BlockPos target, Vec3 observed, List<String> exclusions) {
        return landing(level,player,target,observed,exclusions,0);
    }
    public static Vec3 landing(Level level, Entity player, BlockPos target, Vec3 observed, List<String> exclusions, int lookupHeight) {
        if (lookupHeight < 0 || lookupHeight > 64) throw new IllegalArgumentException("Invalid placement lookup height");
        var dimensions = Body.of(player);
        if (!dimensions.valid() || footprint(player,target) == null) return null;

        int remaining = 4096;
        for (int offset = 0; offset <= lookupHeight; offset++) {
            var support = target.above(offset);
            if (support.getY() >= level.getMaxBuildHeight()) break;
            var state = level.getBlockState(support);
            if (blocked(state,exclusions)) return null;
            var shape = state.getCollisionShape(level,support,net.minecraft.world.phys.shapes.CollisionContext.of(player));
            var pieces = shape.toAabbs();
            // Stay on the connected surface. Never skip an air gap to a ceiling.
            if (pieces.isEmpty() || pieces.size() > 512 || !state.getFluidState().isEmpty()) return null;
            var candidates = landingPoints(pieces, observed.subtract(support.getX(), support.getY(), support.getZ()),
                    dimensions.halfX, dimensions.halfZ);
            for (var point : candidates) {
                double x = support.getX() + point.x, z = support.getZ() + point.z;
                double y = support.getY() + point.y;
                if (!Double.isFinite(y) || y < support.getY() || y < level.getMinBuildHeight()
                        || y + dimensions.height > level.getMaxBuildHeight()) continue;
                var body = new AABB(x-dimensions.halfX,y+1e-5,z-dimensions.halfZ,
                        x+dimensions.halfX,y+dimensions.height,z+dimensions.halfZ);
                if (!(body.minX < body.maxX && body.minY < body.maxY && body.minZ < body.maxZ)) return null;
                if (!level.getWorldBorder().isWithinBounds(body)) continue;
                var low = BlockPos.containing(body.minX,body.minY,body.minZ);
                var high = BlockPos.containing(Math.nextDown(body.maxX),Math.nextDown(body.maxY),Math.nextDown(body.maxZ));
                long sizeX = (long)high.getX()-low.getX()+1, sizeY = (long)high.getY()-low.getY()+1, sizeZ = (long)high.getZ()-low.getZ()+1;
                if (sizeX > remaining || sizeY > remaining || sizeZ > remaining || sizeX*sizeY*sizeZ > remaining) return null;
                remaining -= (int)(sizeX*sizeY*sizeZ);
                if (!level.noCollision(player,body)) continue;
                boolean bad = false;
                for (var pos : BlockPos.betweenClosed(low,high)) {
                    var occupied = level.getBlockState(pos);
                    if (blocked(occupied,exclusions) || !occupied.getFluidState().isEmpty()) { bad = true; break; }
                }
                if (!bad) return new Vec3(x,y,z);
            }
            if (pieces.stream().noneMatch(box -> box.maxY >= 1)) break;
        }
        return null;
    }

    /** Local coordinates. Try the aimed tread first, then nearby faces within the leased column. */
    static List<Vec3> landingPoints(List<AABB> pieces, Vec3 hit, double halfX, double halfZ) {
        var points = new LinkedHashSet<Vec3>();
        double x = centre(hit.x,0,halfX), z = centre(hit.z,0,halfZ);
        for (var box : pieces) {
            if (x >= box.minX && x <= box.maxX && z >= box.minZ && z <= box.maxZ)
                points.add(new Vec3(x,box.maxY,z));
            double px = inset(hit.x,box.minX,box.maxX,halfX);
            double pz = inset(hit.z,box.minZ,box.maxZ,halfZ);
            if (px >= halfX && px <= 1-halfX && pz >= halfZ && pz <= 1-halfZ)
                points.add(new Vec3(px,box.maxY,pz));
        }
        return points.stream().sorted(Comparator.comparingDouble(hit::distanceToSqr)).limit(16).toList();
    }

    private static double inset(double hit,double min,double max,double half) {
        double margin = half + 1e-5;
        return max-min > margin*2 ? Math.clamp(hit,min+margin,max-margin) : (min+max)*.5;
    }
}
