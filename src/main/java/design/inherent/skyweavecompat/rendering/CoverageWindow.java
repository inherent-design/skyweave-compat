package design.inherent.skyweavecompat.rendering;

/** Native source coordinates and compact column indexing, independent of game APIs. */
public record CoverageWindow(int minX, int maxX, int minZ, int maxZ) {
    public CoverageWindow {
        if (minX < 0 || minZ < 0 || maxX > CoverageColumns.WIDTH || maxZ > CoverageColumns.WIDTH
                || minX >= maxX || minZ >= maxZ) throw new IllegalArgumentException("Invalid coverage window");
    }

    public int index(int x, int z) {
        if (x < minX || x >= maxX || z < minZ || z >= maxZ) throw new IndexOutOfBoundsException("Outside coverage window");
        return (x - minX) * (maxZ - minZ) + z - minZ;
    }
}
