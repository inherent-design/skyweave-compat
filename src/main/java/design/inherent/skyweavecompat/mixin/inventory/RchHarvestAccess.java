/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.inventory;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Exact optional RCH helpers; never selected without its admitted providers. */
@Mixin(targets = "io.github.jamalam360.rightclickharvest.RightClickHarvest", remap = false)
public interface RchHarvestAccess {
    @Invoker("completeHarvest")
    static InteractionResult skyweave$complete(Level level, BlockState state, BlockPos pos, Player player,
            InteractionHand hand, ItemStack tool, boolean hoe, boolean replant, Runnable change) {
        throw new AssertionError("RCH invoker not transformed");
    }
    @Invoker("dropStacks")
    static void skyweave$drops(BlockState state, ServerLevel level, BlockPos pos, Entity player,
            ItemStack tool, boolean replant) { throw new AssertionError("RCH invoker not transformed"); }
    @Invoker("isHoe")
    static boolean skyweave$isHoe(ItemStack tool) { throw new AssertionError("RCH invoker not transformed"); }
}
