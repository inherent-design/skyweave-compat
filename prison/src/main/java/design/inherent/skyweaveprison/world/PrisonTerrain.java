package design.inherent.skyweaveprison.world;

/** Only independently identified prison generators can supply operator entry geometry. */
public sealed interface PrisonTerrain permits SpatialPrisonGenerator {
    record Point(int x,int y,int z) {}
    Point entry(int regionX,int regionZ);
}
