package design.inherent.skyweaveprison.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Read-only accepted plans from one generator. Coordinates and inclusive bounds are in Overworld blocks. */
public record MainIslands(int spacing, int halo, Source source, Surface surface) {
    public MainIslands(int spacing,int halo,Source source) { this(spacing,halo,source,(main,x,z)->false); }
    /** Bound immutable metadata, safe to query on a worker. Methods must not
     * inspect levels, chunks or players. Replace the provider/surface binding
     * when its generation inputs change. */
    @FunctionalInterface public interface Surface {
        boolean belongs(Main main,int x,int z);
        /** Additional regions require an explicit, dry provider preview. */
        default boolean previewsDry(Main main,int x,int z) { return false; }
        /** The observer receives only operation names, never a partial decision. */
        default boolean previewsDry(Main main,int x,int z,java.util.function.Consumer<PreviewStep> entered) {
            return previewsDry(main,x,z);
        }
        /** Only ranks the initial ticket. Providers can use cheaper, provisional geometry here. */
        default boolean previewsOpening(Main main,int x,int z,java.util.function.Consumer<PreviewStep> entered) {
            return previewsDry(main,x,z,entered);
        }
    }
    public enum PreviewStep { DISPATCH, EXTERIOR, OWNER, COLUMN, OCEAN, RIVER }
    public record Key(int cellX, int cellZ, long seed) {}
    public record Main(Key key, int x, int y, int z, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        public Main {
            Objects.requireNonNull(key);
            if (x < minX || x > maxX || z < minZ || z > maxZ || minY > maxY)
                throw new IllegalArgumentException("Invalid main island bounds");
        }
        public int blockX() { return Math.floorDiv(x,8); }
        public int blockZ() { return Math.floorDiv(z,8); }
        public double projectedX() { return x / 8.0; }
        public double projectedZ() { return z / 8.0; }
    }
    @FunctionalInterface public interface Source {
        /** Null for a rejected or empty cell. Never return a companion. */
        Main accepted(int cellX, int cellZ);
    }
    public MainIslands {
        Objects.requireNonNull(source);
        Objects.requireNonNull(surface);
        if (spacing < 1 || halo < 0 || halo > 16)
            throw new IllegalArgumentException("Unsupported island spacing or search reach");
    }
    /** Validate an earlier immutable descriptor against this live metadata source.
     * This never asks a level for terrain or grants a player fact. */
    public boolean accepts(Main main) {
        return main!=null && main.equals(source.accepted(main.key().cellX(),main.key().cellZ()));
    }

    public Cursor query(int minX, int minZ, int maxX, int maxZ) {
        if (minX > maxX || minZ > maxZ) throw new IllegalArgumentException("Reversed island query");
        int x = Math.subtractExact(Math.floorDiv(minX,spacing),halo);
        int z = Math.subtractExact(Math.floorDiv(minZ,spacing),halo);
        long width = (long)Math.floorDiv(maxX,spacing) + halo - x + 1;
        long depth = (long)Math.floorDiv(maxZ,spacing) + halo - z + 1;
        if (width > 1024 || depth > 1024 || width * depth > 1024)
            throw new IllegalArgumentException("Island query exceeds 1024 cells");
        return new Cursor(x,z,(int)width,(int)(width*depth));
    }

    public final class Cursor {
        private final int x, z, width, count;
        private int index;
        private Cursor(int x, int z, int width, int count) {
            this.x=x; this.z=z; this.width=width; this.count=count;
        }
        int consumed() { return index; }
        public boolean done() { return index == count; }
        public List<Main> read(int budget) {
            if (budget < 1 || budget > 64) throw new IllegalArgumentException("Invalid island batch");
            var result = new ArrayList<Main>();
            for (int i=0; i<budget && !done(); i++, index++) {
                int cx = Math.addExact(x,index%width), cz = Math.addExact(z,index/width);
                var main = source.accepted(cx,cz);
                if (main == null) continue;
                if (main.key.cellX != cx || main.key.cellZ != cz)
                    throw new IllegalStateException("Island returned by the wrong cell");
                result.add(main);
            }
            return List.copyOf(result);
        }
    }
}
