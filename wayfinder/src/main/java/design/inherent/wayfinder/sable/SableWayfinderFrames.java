package design.inherent.wayfinder.sable;

import design.inherent.wayfinder.SightRay;
import design.inherent.wayfinder.WayfinderFrames;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.SubLevel;
import java.util.Iterator;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Conservative loaded-construct envelopes, never projected/storage block reads. Sable 2.0.7. */
public final class SableWayfinderFrames implements WayfinderFrames {
    private final SubLevelContainer container;
    private final Iterator<? extends SubLevel> ships;
    private final SightRay ray;
    private double first = Double.POSITIVE_INFINITY;

    public SableWayfinderFrames(Level level, SightRay ray) {
        this.ray = ray;
        container = SubLevelContainer.getContainer(level);
        if (container == null) throw new IllegalStateException("Sable level container is unavailable");
        ships = container.getAllSubLevels().iterator();
        if (storage(BlockPos.containing(ray.x(),ray.y(),ray.z()))) first = 0;
    }

    @Override public boolean advance(int budget) {
        for (int work = 0; work < budget && ships.hasNext(); work++) {
            var ship = ships.next();
            if (ship.isRemoved()) continue;
            var box = ship.boundingBox();
            // A tracked assembly has a zero box until physics publishes its first
            // transform. It cannot establish that a ray is clear on this tick.
            if (!(box.minX() < box.maxX() && box.minY() < box.maxY() && box.minZ() < box.maxZ())) {
                first = 0;
                return true;
            }
            var intersection = ray.intersect(box.minX(),box.minY(),box.minZ(),box.maxX(),box.maxY(),box.maxZ());
            if (intersection != null) first = Math.min(first,intersection.enter());
        }
        return !ships.hasNext();
    }
    @Override public double firstDistance() { return first; }
    @Override public boolean storage(BlockPos position) { return container.inBounds(position); }
    @Override public boolean storage(net.minecraft.world.level.ChunkPos position) { return container.inBounds(position); }
}
