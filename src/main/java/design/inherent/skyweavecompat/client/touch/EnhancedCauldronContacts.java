package design.inherent.skyweavecompat.client.touch;

import design.inherent.skyweavecompat.mixin.client.touch.TouchCauldronHeightAccess;
import net.mehvahdjukaar.amendments.common.block.LiquidCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Native level identity and native content height have different domains. */
public final class EnhancedCauldronContacts {
    private EnhancedCauldronContacts() {}

    private static boolean enhanced(BlockState state) {
        return state.getBlock().getClass() == LiquidCauldronBlock.class
                && state.hasProperty(LiquidCauldronBlock.LEVEL);
    }

    /** Only the original change detector consumes this value; hover's full-at-three rules stay native. */
    public static int changedLevel(BlockState state, int original) {
        return enhanced(state) ? state.getValue(LiquidCauldronBlock.LEVEL) : original;
    }

    /** Spots.top consumes model pixels; the original virtual content-height method returns blocks. */
    public static double surfaceUnits(BlockState state, double original) {
        if (!enhanced(state) || !(state.getBlock() instanceof TouchCauldronHeightAccess access)) return original;
        double height = access.skyweave$touchContentHeight(state);
        return Double.isFinite(height) && height > 0 && height <= 1 ? height * 16 : original;
    }
}
