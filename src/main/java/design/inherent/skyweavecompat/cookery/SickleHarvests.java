/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.cookery;

import com.github.ysbbbbbb.kaleidoscopecookery.api.event.SickleHarvestEvent;
import com.github.ysbbbbbb.kaleidoscopecookery.block.crop.BaseCropBlock;
import com.github.ysbbbbbb.kaleidoscopecookery.block.crop.LettuceCropBlock;
import com.github.ysbbbbbb.kaleidoscopecookery.block.crop.RiceCropBlock;
import com.github.ysbbbbbb.kaleidoscopecookery.block.crop.TeaTreeBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;

/** Use the plant's own hand harvest, after Cookery's permission, blacklist and event checks. */
public final class SickleHarvests {
    private record Harvest(Player player, Level level, BlockPos pos) {}
    private static final ThreadLocal<Harvest> CURRENT = new ThreadLocal<>();
    private SickleHarvests() {}

    public static void register() { NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, SickleHarvests::harvest); }

    public static boolean nativeHarvest(Player player, Level level, BlockPos pos) {
        var current = CURRENT.get();
        return current != null && current.player == player && current.level == level && current.pos.equals(pos);
    }

    private static void harvest(SickleHarvestEvent event) {
        var player = event.getEntity();
        var level = player.level();
        var state = event.getHarvestState();
        var pos = event.getHarvestPos();
        // These annual subclasses need the original harvest/replant path. Lettuce has no
        // hand harvest; rice also redirects upper segments and preserves root waterlogging.
        if (state.getBlock() instanceof LettuceCropBlock || state.getBlock() instanceof RiceCropBlock) return;
        boolean mature;
        if (state.getBlock() instanceof SweetBerryBushBlock)
            mature = state.getValue(SweetBerryBushBlock.AGE) > 1;
        else if (state.is(Blocks.CAVE_VINES) || state.is(Blocks.CAVE_VINES_PLANT))
            mature = CaveVines.hasGlowBerries(state);
        else if (state.getBlock() instanceof BaseCropBlock crop) mature = crop.isMaxAge(state);
        else if (state.getBlock() instanceof TeaTreeBlock tea) mature = tea.isMaxAge(state);
        else return;
        // Immature perennial plants must also bypass the destructive generic BushBlock branch.
        event.setCanceled(true);
        if (!mature || level.isClientSide()) return;
        var previous = CURRENT.get();
        CURRENT.set(new Harvest(player, level, pos.immutable()));
        try {
            var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
            boolean harvested = state.getBlock() instanceof SweetBerryBushBlock
                    || state.is(Blocks.CAVE_VINES) || state.is(Blocks.CAVE_VINES_PLANT)
                    ? state.useWithoutItem(level, player, hit).consumesAction()
                    : state.useItemOn(event.getSickle(), level, player, InteractionHand.MAIN_HAND, hit).consumesAction();
            event.setCostDurability(harvested);
        } finally {
            if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
        }
    }
}
