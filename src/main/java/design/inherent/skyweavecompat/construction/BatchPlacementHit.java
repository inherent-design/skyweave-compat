package design.inherent.skyweavecompat.construction;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Translate the original hit with its batch target, preserving face-boundary coordinates. */
public final class BatchPlacementHit {
    private BatchPlacementHit() {}

    public static Vec3 translate(Vec3 hit, BlockPos first, BlockPos target) {
        return hit.add((double) target.getX() - first.getX(),
                (double) target.getY() - first.getY(), (double) target.getZ() - first.getZ());
    }
}
