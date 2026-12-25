package design.inherent.skyweavecompat.climate;

import dev.ryanhcode.sable.Sable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Enter only when the Sable climate adapter is enabled. */
public final class SableTemperature {
    private SableTemperature() {}

    public static BlockPos parent(Level level, BlockPos position) {
        if (Sable.HELPER.getContaining(level, position) == null) return position;
        var parent = Sable.HELPER.projectOutOfSubLevel(level, position.getCenter());
        if (!Double.isFinite(parent.x) || !Double.isFinite(parent.y) || !Double.isFinite(parent.z)) return position;
        return BlockPos.containing(parent);
    }
}
