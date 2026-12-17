package design.inherent.skyweaveprison.world;

/** Pure, order-independent regional routes, districts, and connector decisions. */
public final class RegionPlan {
    public static final int CELLS = 8;
    public static final int CELL_SIZE = 16;
    public static final int REGION_SIZE = CELLS * CELL_SIZE;
    public enum District { HALL, ROOM, SERVICE, COURTYARD }
    public record Cell(int x, int z) {}
    private final long seed;

    public RegionPlan(long seed) { this.seed = seed; }
    public static int region(int block) { return Math.floorDiv(block, REGION_SIZE); }
    public static Cell cell(int blockX, int blockZ) {
        return new Cell(Math.floorDiv(blockX, CELL_SIZE), Math.floorDiv(blockZ, CELL_SIZE));
    }
    public static boolean route(Cell c) {
        int x = Math.floorMod(c.x, CELLS), z = Math.floorMod(c.z, CELLS);
        return x == 4 || z == 4 || (x >= 1 && x <= 6 && (z == 1 || z == 6))
                || (z >= 1 && z <= 6 && (x == 1 || x == 6));
    }
    public District district(Cell c) {
        int x = Math.floorMod(c.x, CELLS), z = Math.floorMod(c.z, CELLS);
        if (x >= 3 && x <= 5 && z >= 3 && z <= 5) return District.COURTYARD;
        if (route(c)) return District.HALL;
        return (mix(seed ^ ((long)c.x << 32) ^ Integer.toUnsignedLong(c.z)) & 3) == 0
                ? District.SERVICE : District.ROOM;
    }
    /** Only the central route crosses regional boundaries; all other rooms reach it. */
    public boolean connects(Cell a, Cell b) {
        if (Math.abs((long)a.x - b.x) + Math.abs((long)a.z - b.z) != 1) return false;
        boolean boundary = Math.floorDiv(a.x, CELLS) != Math.floorDiv(b.x, CELLS)
                || Math.floorDiv(a.z, CELLS) != Math.floorDiv(b.z, CELLS);
        if (boundary) return route(a) && route(b)
                && (Math.floorMod(a.x, CELLS) == 4 || Math.floorMod(a.z, CELLS) == 4);
        if (district(a) == District.COURTYARD && district(b) == District.COURTYARD) return true;
        return (route(a) && route(b)) || parent(a).equals(b) || parent(b).equals(a);
    }
    private static Cell parent(Cell c) {
        int x = Math.floorMod(c.x, CELLS), z = Math.floorMod(c.z, CELLS);
        if (route(c)) return c;
        return x != 4 ? new Cell(c.x + Integer.signum(4 - x), c.z)
                : new Cell(c.x, c.z + Integer.signum(4 - z));
    }
    public static long mix(long value) {
        value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
        value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
        return value ^ (value >>> 31);
    }
}
