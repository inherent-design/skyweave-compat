package design.inherent.skyweaveprison.world;

import java.util.*;

/**
 * Finite structural volumes for the spatial prototype. No world, resource, or cache owner is
 * captured here. Bounds are half-open; an explicit clearing volume differs from unowned space.
 */
public final class PrisonSpatialPlan {
    public enum Material {
        UNOWNED(false), AIR(false), WALL(true), FLOOR(true), DETAIL(true), LIGHT(true),
        STAIR_NORTH(true), STAIR_EAST(true), STAIR_SOUTH(true), STAIR_WEST(true),
        TRIM(true), DECK(true), SKY(true), EXIT(false),
        QUARTZ(true), GLASS(true), BARS(true), CROSS_BARS(true), WOOL(true), BOOKS(true), WOOD(true), TROUGH(true),
        PANEL(true), FITTING(true), MASONRY(true), IRON(true), BENCH(true), CELL_BRICK(true);

        private final boolean solid;
        Material(boolean solid) { this.solid = solid; }
        public boolean solid() { return solid; }
        public Material rotated(int turns) {
            if ((turns&1)!=0) {
                if (this==BARS) return CROSS_BARS;
                if (this==CROSS_BARS) return BARS;
            }
            var stairs=List.of(STAIR_NORTH,STAIR_EAST,STAIR_SOUTH,STAIR_WEST);
            int index=stairs.indexOf(this);
            return index<0?this:stairs.get(Math.floorMod(index+turns,4));
        }
    }

    public record Point(int x, int y, int z) {}

    public record Box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        public Box {
            if (minX >= maxX || minY >= maxY || minZ >= maxZ
                    || minX < -30_000_000 || maxX > 30_000_000
                    || minZ < -30_000_000 || maxZ > 30_000_000
                    || minY < -2032 || maxY > 2032)
                throw new IllegalArgumentException("Invalid structural volume bounds");
        }
        public boolean contains(int x, int y, int z) {
            return x >= minX && x < maxX && y >= minY && y < maxY && z >= minZ && z < maxZ;
        }
        boolean contains(Box other) {
            return other.minX >= minX && other.maxX <= maxX && other.minY >= minY
                    && other.maxY <= maxY && other.minZ >= minZ && other.maxZ <= maxZ;
        }
        boolean column(int x, int z) { return x >= minX && x < maxX && z >= minZ && z < maxZ; }
        public Box shifted(int x, int y, int z) {
            return new Box(Math.addExact(minX,x), Math.addExact(minY,y), Math.addExact(minZ,z),
                    Math.addExact(maxX,x), Math.addExact(maxY,y), Math.addExact(maxZ,z));
        }
    }

    /** Higher priority wins; equal-priority conflicting materials are rejected at construction. */
    public record Volume(String id, Box box, Material material, int priority) {
        public Volume {
            if (id == null || !id.matches("[a-z0-9_/-]{1,96}") || box == null || material == null
                    || material == Material.UNOWNED || priority < 0 || priority > 100)
                throw new IllegalArgumentException("Invalid structural volume");
        }
    }

    public record Run(int minY, int maxY, Material material) {
        public Run {
            if (minY >= maxY || material == null || material == Material.UNOWNED)
                throw new IllegalArgumentException("Invalid owned column run");
        }
    }

    @FunctionalInterface
    public interface Sink {
        void column(int x, int z, int minY, int maxY, Material material);
    }

    public enum Fixture {
        TABLE, BASIN, SINK, TOILET, DESK, STOVE, LOOM, CRAFT, SMITH, FURNACE, ANVIL,
        FOOD, MEDICAL, STAFF, LAUNDRY, SERVICE;
        public boolean cache() {
            return switch (this) {
                case FOOD, MEDICAL, STAFF, LAUNDRY, SERVICE -> true;
                default -> false;
            };
        }
        public boolean workstation() { return this==LOOM || this==CRAFT || this==SMITH || this==FURNACE || this==ANVIL; }
    }
    /** Horizontal facing in clockwise quarter turns from north. */
    public record Fitting(Fixture fixture,int facing,long seed) {}

    private final Map<Point,Fitting> fittings;
    public Map<Point,Fitting> fittings() { return fittings; }
    private final Box bounds;
    private final List<Volume> volumes;
    private final Map<Long, List<Volume>> chunks;

    public PrisonSpatialPlan(Box bounds, Collection<Volume> input) {
        this(bounds,input,Map.of(),2048);
    }

    // Several complexes can meet in one clipped region. Limit both aggregate and per-chunk work.
    static PrisonSpatialPlan furnished(Box bounds,Collection<Volume> input,Map<Point,Fitting> fittings) {
        return new PrisonSpatialPlan(bounds,input,fittings,16384);
    }

    private PrisonSpatialPlan(Box bounds,Collection<Volume> input,Map<Point,Fitting> fittings,int limit) {
        Objects.requireNonNull(bounds);
        if (bounds.maxX - bounds.minX > 512 || bounds.maxZ - bounds.minZ > 512
                || bounds.maxY - bounds.minY > 384 || input.isEmpty() || input.size() > limit)
            throw new IllegalArgumentException("Spatial plan exceeds finite prototype bounds");
        this.bounds = bounds;
        volumes = input.stream().sorted(Comparator.comparing(Volume::id)).toList();
        var names = new HashSet<String>();
        var index = new HashMap<Long, List<Volume>>();
        for (var volume : volumes) {
            if (!names.add(volume.id) || !bounds.contains(volume.box))
                throw new IllegalArgumentException("Duplicate or out-of-bounds structural volume");
            var box = volume.box;
            for (int x = Math.floorDiv(box.minX,16); x <= Math.floorDiv(box.maxX-1,16); x++)
                for (int z = Math.floorDiv(box.minZ,16); z <= Math.floorDiv(box.maxZ-1,16); z++)
                    index.computeIfAbsent(key(x,z), ignored -> new ArrayList<>()).add(volume);
        }
        // Intersecting volumes necessarily share a chunk. Retain the single
        // pair scan for the published layouts, even for district-wide boxes.
        if (limit==2048) validatePairs(volumes);
        else for (var group:index.values()) validatePairs(group);
        var immutable = new HashMap<Long,List<Volume>>();
        index.forEach((key,value) -> immutable.put(key,List.copyOf(value)));
        chunks = Map.copyOf(immutable);
        this.fittings=Map.copyOf(fittings);
        for (var point : fittings.keySet())
            if (materialAt(point.x,point.y,point.z)!=Material.FITTING)
                throw new IllegalArgumentException("Lost fitting at "+point);
    }

    private static void validatePairs(List<Volume> group) {
        if (group.size()>2048) throw new IllegalArgumentException("Structural chunk budget exceeded");
        for (int i=0; i<group.size(); i++)
            for (int j=i+1; j<group.size(); j++) {
                var a=group.get(i); var b=group.get(j);
                if (a.priority == b.priority && a.material != b.material && overlap(a.box,b.box))
                    throw new IllegalArgumentException("Ambiguous structural write: "+a.id+" / "+b.id);
            }
    }

    private static boolean overlap(Box a, Box b) {
        return a.minX < b.maxX && b.minX < a.maxX && a.minY < b.maxY && b.minY < a.maxY
                && a.minZ < b.maxZ && b.minZ < a.maxZ;
    }
    private static long key(int x,int z) { return ((long)x << 32) | Integer.toUnsignedLong(z); }
    private List<Volume> candidates(int x,int z) {
        return chunks.getOrDefault(key(Math.floorDiv(x,16),Math.floorDiv(z,16)),List.of());
    }
    private static Material resolve(List<Volume> candidates,int x,int y,int z) {
        Material result = Material.UNOWNED;
        int priority = -1;
        for (var volume : candidates) if (volume.priority > priority && volume.box.contains(x,y,z)) {
            priority = volume.priority; result = volume.material;
        }
        return result;
    }
    public Box bounds() { return bounds; }
    public List<Volume> volumes() { return volumes; }
    public Material materialAt(int x,int y,int z) { return resolve(candidates(x,z),x,y,z); }

    /** Resolve final intervals directly: no fill-then-excavate writes or full-volume cell array. */
    public List<Run> column(int x,int z) {
        var relevant = candidates(x,z).stream().filter(v -> v.box.column(x,z)).toList();
        if (relevant.isEmpty()) return List.of();
        var boundaries = new TreeSet<Integer>();
        for (var v : relevant) { boundaries.add(v.box.minY); boundaries.add(v.box.maxY); }
        var points = new ArrayList<>(boundaries);
        var runs = new ArrayList<Run>();
        for (int i=1; i<points.size(); i++) {
            int from=points.get(i-1), to=points.get(i);
            var material=resolve(relevant,x,from,z);
            if (material == Material.UNOWNED) continue;
            if (!runs.isEmpty()) {
                var last=runs.getLast();
                if (material!=Material.FITTING && last.maxY == from && last.material == material) {
                    runs.set(runs.size()-1,new Run(last.minY,to,material)); continue;
                }
            }
            runs.add(new Run(from,to,material));
        }
        return List.copyOf(runs);
    }

    public int topSolid(int x,int z) {
        var column=column(x,z);
        for (int i=column.size()-1; i>=0; i--) if (column.get(i).material.solid()) return column.get(i).maxY;
        return bounds.minY;
    }

    /** Emits only this chunk's intersection, including intentional air, in a stable order. */
    public void emitChunk(int chunkX,int chunkZ,Sink sink) {
        Objects.requireNonNull(sink);
        if (!chunks.containsKey(key(chunkX,chunkZ))) return;
        int minX=Math.multiplyExact(chunkX,16), minZ=Math.multiplyExact(chunkZ,16);
        for (int x=Math.max(minX,bounds.minX); x<Math.min((long)minX+16,bounds.maxX); x++)
            for (int z=Math.max(minZ,bounds.minZ); z<Math.min((long)minZ+16,bounds.maxZ); z++)
                for (var run : column(x,z)) sink.column(x,z,run.minY,run.maxY,run.material);
    }

    /** Unit-step walking only. This does not admit climbing or model a native player collision. */
    public boolean standable(Point floor) {
        return materialAt(floor.x,floor.y,floor.z).solid()
                && !materialAt(floor.x,floor.y+1,floor.z).solid()
                && !materialAt(floor.x,floor.y+2,floor.z).solid();
    }
}
