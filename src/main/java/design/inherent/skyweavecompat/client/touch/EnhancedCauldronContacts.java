package design.inherent.skyweavecompat.client.touch;

import design.inherent.skyweavecompat.mixin.client.touch.TouchCauldronHeightAccess;
import java.util.List;
import net.mehvahdjukaar.amendments.common.block.DyeCauldronBlock;
import net.mehvahdjukaar.amendments.common.block.LiquidCauldronBlock;
import net.mehvahdjukaar.amendments.common.recipe.CauldronRecipeUtils;
import net.mehvahdjukaar.amendments.common.tile.LiquidCauldronBlockTile;
import net.mehvahdjukaar.amendments.configs.CommonConfigs;
import net.mehvahdjukaar.amendments.events.behaviors.CauldronConversion;
import net.mehvahdjukaar.moonlight.api.fluids.SoftFluidStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Native level identity and native content height have different domains. */
public final class EnhancedCauldronContacts {
    private EnhancedCauldronContacts() {}

    private static boolean enhanced(BlockState state) {
        return state.getBlock().getClass() == LiquidCauldronBlock.class
                && state.hasProperty(LiquidCauldronBlock.LEVEL)
                || state.getBlock().getClass() == DyeCauldronBlock.class
                && state.hasProperty(DyeCauldronBlock.LEVEL);
    }

    /** Only the original change detector consumes this value. */
    public static int changedLevel(BlockState state, int original) {
        if (!enhanced(state)) return original;
        return state.getBlock().getClass() == DyeCauldronBlock.class
                ? state.getValue(DyeCauldronBlock.LEVEL) : state.getValue(LiquidCauldronBlock.LEVEL);
    }

    /** Spots.top consumes model pixels; the original virtual content-height method returns blocks. */
    public static double surfaceUnits(BlockState state, double original) {
        if (!enhanced(state) || !(state.getBlock() instanceof TouchCauldronHeightAccess access)) return original;
        double height = access.skyweave$touchContentHeight(state);
        return Double.isFinite(height) && height > 0 && height <= 1 ? height * 16 : original;
    }

    /** Qualify anticipation without invoking a use, consuming fluid, or replacing the native Spot owner. */
    public static boolean hoverAllowed(boolean original, AbstractClientPlayer player, BlockPos pos, BlockState state) {
        var level = player.level();
        // ClientLevel.hasChunk is not a readiness check. Do not acquire a missing chunk for a pose.
        if (!(level instanceof net.minecraft.client.multiplayer.ClientLevel client)
                || client.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null
                || level.getBlockState(pos) != state || player.isSecondaryUseActive()) return original;
        var hand = player.getMainHandItem();
        if (state.is(Blocks.CAULDRON)) {
            return original || Boolean.TRUE.equals(CommonConfigs.LIQUID_CAULDRON.get())
                    && CauldronConversion.getNewState(pos, level, hand.copy()) != null;
        }
        if (state.is(Blocks.WATER_CAULDRON) && hand.getItem() instanceof DyeItem)
            return Boolean.TRUE.equals(CommonConfigs.DYE_WATER.get());
        if (!enhanced(state) || !(level.getBlockEntity(pos) instanceof LiquidCauldronBlockTile tile)
                || tile.getClass() != LiquidCauldronBlockTile.class) return original;
        var tank = tile.getSoftFluidTank();
        boolean dye = state.getBlock().getClass() == DyeCauldronBlock.class;
        String tankClass = "net.mehvahdjukaar.amendments.common.tile.LiquidCauldronBlockTile$" + (dye ? "2" : "1");
        if (!tank.getClass().getName().equals(tankClass)) return original;
        // The native dye tank accepts a dye item even when its level stays unchanged.
        if (dye && hand.getItem() instanceof DyeItem) return true;
        var fluid = tank.getFluid();
        // interactWithItem(..., true) is NOT a simulation in this pin: fillItem shrinks the real fluid.
        // toItem constructs a result; additionally use a copy so the original fluid remains caller-owned.
        if (fluid.copy().toItem(hand.copy()) != null) return true;
        var offered = SoftFluidStack.fromItem(hand.copy(), level.registryAccess());
        if (offered != null && offered.getFirst().getCount() > 0
                && tank.addFluid(offered.getFirst(), true) == offered.getFirst().getCount()) return true;
        // Native hand crafting is a separate route. Query the first native recipe on copied inputs;
        // do not execute the repeated crafting loop, world effects, or player result publication.
        return Boolean.TRUE.equals(CommonConfigs.CAULDRON_HAND_CRAFTING.get())
                && CauldronRecipeUtils.craft(level, state.getValue(LiquidCauldronBlock.BOILING), tank.getCapacity(),
                        fluid.copy(), List.of(hand.copy())) != null;
    }
}
