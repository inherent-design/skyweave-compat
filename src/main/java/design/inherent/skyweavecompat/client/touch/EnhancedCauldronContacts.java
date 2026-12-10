package design.inherent.skyweavecompat.client.touch;

import design.inherent.skyweavecompat.mixin.client.touch.TouchCauldronHeightAccess;
import design.inherent.skyweavecompat.mixin.client.touch.TouchCauldronStateAccess;
import design.inherent.skyweavecompat.mixin.client.touch.TouchBlockUseStatesAccess;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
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

    private static boolean supported(BlockState state) {
        return state.is(Blocks.CAULDRON) || state.is(Blocks.WATER_CAULDRON)
                || state.is(Blocks.LAVA_CAULDRON) || state.is(Blocks.POWDER_SNOW_CAULDRON) || enhanced(state);
    }

    /** The native cauldron otherwise points without requesting its existing bounded body reach. */
    public static boolean reachPolicy(strm.touchnmotion.interaction.InteractionContext context,
            strm.touchnmotion.blockuse.BlockTarget target, boolean original) {
        if (original || target == null || target.getClass() != strm.touchnmotion.blockuse.vanilla.Cauldron.class)
            return original;
        var mc = net.minecraft.client.Minecraft.getInstance();
        var player = context.player();
        if (!mc.isSameThread() || mc.level == null || player.level() != mc.level) return original;
        var current = TouchBlockUseStatesAccess.skyweave$states().fresh(player.getUUID());
        if (!(current instanceof TouchCauldronStateAccess state) || state.skyweave$target() != target)
            return original;
        var pos = state.skyweave$position();
        return pos != null && mc.level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null
                && supported(mc.level.getBlockState(pos));
    }

    /** The native hover API has no hand argument; use the offhand only when the main hand is empty. */
    public static ItemStack anticipationStack(AbstractClientPlayer player, BlockState state, ItemStack original) {
        return supported(state) && original.isEmpty() ? player.getOffhandItem() : original;
    }

    /** Keep native gesture expiry, motion, body application, and active-arm protection authoritative. */
    public static boolean presentationRight(AbstractClientPlayer player, Object state, boolean original) {
        if (!(state instanceof TouchCauldronStateAccess access)
                || access.skyweave$target() == null
                || access.skyweave$target().getClass() != strm.touchnmotion.blockuse.vanilla.Cauldron.class)
            return original;
        var mc = net.minecraft.client.Minecraft.getInstance();
        BlockPos pos = access.skyweave$position();
        if (!mc.isSameThread() || mc.level == null || player.level() != mc.level || pos == null
                || mc.level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null
                || !supported(mc.level.getBlockState(pos))) return original;
        // The native caller clears expired gestures before choosing a hand. Its swing hand
        // identifies the accepted action even after a container has changed or become empty.
        InteractionHand hand = access.skyweave$gesture() != null ? player.swingingArm
                : player.getMainHandItem().isEmpty() && !player.getOffhandItem().isEmpty() ? InteractionHand.OFF_HAND : null;
        if (hand == null) return original;
        return (player.getMainArm() == HumanoidArm.RIGHT) == (hand == InteractionHand.MAIN_HAND);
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
                || level.getBlockState(pos) != state) return original;
        // NeoForge permits native item-defined sneak bypass only when both hands allow it.
        // Query copies; do not fire speculative interaction events or issue a use.
        if (player.isSecondaryUseActive() && supported(state)
                && !(player.getMainHandItem().copy().doesSneakBypassUse(level, pos, player)
                && player.getOffhandItem().copy().doesSneakBypassUse(level, pos, player))) return false;
        var hand = anticipationStack(player, state, player.getMainHandItem());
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
