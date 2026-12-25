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
        PANEL(true), FITTING(true), MASONRY(true), IRON(true), BENCH(true), CELL_BRICK(true),
        COT(true), LINEN(true), BLANKET(true), ENAMEL(true),
        MIRROR_NORTH(true), MIRROR_EAST(true), MIRROR_SOUTH(true), MIRROR_WEST(true),
        CAGE_NORTH(true), CAGE_EAST(true), CAGE_SOUTH(true), CAGE_WEST(true),
        BLUE_NORTH(true), BLUE_EAST(true), BLUE_SOUTH(true), BLUE_WEST(true),
        BED_HEAD_NORTH(true), BED_HEAD_EAST(true), BED_HEAD_SOUTH(true), BED_HEAD_WEST(true),
        BED_FOOT_NORTH(true), BED_FOOT_EAST(true), BED_FOOT_SOUTH(true), BED_FOOT_WEST(true),
        BAG_HEAD_NORTH(true), BAG_HEAD_EAST(true), BAG_HEAD_SOUTH(true), BAG_HEAD_WEST(true),
        BAG_FOOT_NORTH(true), BAG_FOOT_EAST(true), BAG_FOOT_SOUTH(true), BAG_FOOT_WEST(true),
        RAIL_NORTH(true), RAIL_EAST(true), RAIL_SOUTH(true), RAIL_WEST(true);

        private static final Material[] ALL=values();
        private final boolean solid;
        Material(boolean solid) { this.solid = solid; }
        public boolean solid() { return solid; }
        // Directional families are contiguous N/E/S/W groups. Reflect room
        // depth before rotating the complete district around the anchor.
        public boolean bedding() { return ordinal()>=BED_HEAD_NORTH.ordinal() && ordinal()<=BAG_FOOT_WEST.ordinal(); }
        public int facing() {
            if(ordinal()<MIRROR_NORTH.ordinal() || ordinal()>RAIL_WEST.ordinal()) return -1;
            return (ordinal()-MIRROR_NORTH.ordinal())&3;
        }
        public Material rotated(int turns) {
            if ((turns&1)!=0) {
                if (this==BARS) return CROSS_BARS;
                if (this==CROSS_BARS) return BARS;
            }
            if (facing()>=0) {
                int index=facing();
                return ALL[ordinal()-index+((index+turns)&3)];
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
        FOOD, MEDICAL, STAFF, LAUNDRY, SERVICE, WOK, RACK, OIL;
        public boolean cache() {
            return switch (this) {
                case FOOD, MEDICAL, STAFF, LAUNDRY, SERVICE -> true;
                default -> false;
            };
        }
        public boolean workstation() { return this==LOOM || this==CRAFT || this==SMITH || this==FURNACE || this==ANVIL; }
    }
    /** Horizontal facing in clockwise quarter turns from north. */
    public record Fitting(Fixture fixture,int facing,long seed,String table,boolean chest) {
        public boolean pot() {
            if(table.startsWith("reserves/")) return table.endsWith("_2");
            return !chest && table.startsWith("provisions/") && (table.endsWith("_0")
                    || table.equals("provisions/food_1") || table.equals("provisions/medical_1"));
        }
        public boolean shulker() { return table.startsWith("provisions/") && table.endsWith("_3"); }
        public Fitting(Fixture fixture,int facing,long seed) {
            this(fixture,facing,seed,"rooms/"+fixture.name().toLowerCase(Locale.ROOT),false);
        }
    }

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
                || bounds.maxY - bounds.minY > (limit==2048 ? 384 : 480) || input.isEmpty() || input.size() > limit)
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
                    throw new IllegalArgumentException("Ambiguous structural write: "+a+" / "+b);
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

    @FunctionalInterface
    public interface TileSink {
        void tile(int minX, int minZ, int maxX, int maxZ, List<Run> runs);
    }

    /** Partition one 16×16 chunk in plan coordinates. Half-open tiles cover even unowned
     * columns. Only a box edge can change the ordered set of competing volumes. */
    public void columnTiles(int chunkX, int chunkZ, TileSink sink) {
        int x0=Math.multiplyExact(chunkX,16), z0=Math.multiplyExact(chunkZ,16);
        var group=candidates(x0,z0);
        if (group.isEmpty()) {
            sink.tile(x0,z0,x0+16,z0+16,List.of());
            return;
        }
        // Bits 1 through 15 mark internal boundaries. Bit 16 closes the chunk.
        int xs=1<<16;
        for (var v:group) xs |= cuts(v.box.minX,v.box.maxX,x0);
        for (int x=0; xs!=0; xs&=xs-1) {
            int endX=Integer.numberOfTrailingZeros(xs);
            int zs=1<<16;
            for (var v:group) {
                var box=v.box;
                if (box.minX<=x0+x && x0+x<box.maxX) zs |= cuts(box.minZ,box.maxZ,z0);
            }
            for (int z=0; zs!=0; zs&=zs-1) {
                int endZ=Integer.numberOfTrailingZeros(zs);
                sink.tile(x0+x,z0+z,x0+endX,z0+endZ,column(x0+x,z0+z));
                z=endZ;
            }
            x=endX;
        }
    }

    private static int cuts(int min,int max,int origin) {
        return (min>origin ? 1<<(min-origin) : 0) | (max<origin+16 ? 1<<(max-origin) : 0);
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
