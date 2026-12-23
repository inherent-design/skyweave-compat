/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import design.inherent.skyweaveprison.WorkbenchProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.fml.ModList;

/** Observe the selected provider's native vanilla-table conversion. No
 * custom station, grid, provider import or block-entity reconstruction. */
final class WorkbenchTable {
    private WorkbenchTable() {}
    private static final ResourceLocation TABLE=ResourceLocation.parse("visualworkbench:minecraft/crafting_table");
    private static final ResourceLocation GRID=ResourceLocation.parse("visualworkbench:crafting_table");

    static TableConversion.Block block(BlockState state) {
        if (state.getBlock()==Blocks.CRAFTING_TABLE) return TableConversion.Block.VANILLA;
        if (state.getBlock()==Blocks.AIR) return TableConversion.Block.AIR;
        return matches(state) ? TableConversion.Block.PROVIDER : TableConversion.Block.OTHER;
    }

    // Restricted to a claimed vanilla table changing type during the actual
    // interaction. An unrelated listener cannot borrow another listener's
    // later success by replacing the block during the same event.
    static boolean providerWrite() {
        return Provider.SELECTED && StackWalker.getInstance().walk(frames ->
                TableConversion.providerDispatch(frames.map(StackWalker.StackFrame::toStackTraceElement).iterator()));
    }

    private static final class Provider {
        static final boolean SELECTED=ModList.get().getModContainerById(WorkbenchProvider.ID)
                .map(mod->WorkbenchProvider.supported(mod.getModInfo().getVersion().toString())).orElse(false);
    }

    static boolean matches(BlockState state) {
        var block=state.getBlock();
        if (!state.hasBlockEntity() || !(block instanceof EntityBlock)
                || !TABLE.equals(BuiltInRegistries.BLOCK.getKey(block))) return false;
        return Provider.SELECTED && (block.asItem()==Items.CRAFTING_TABLE
                || Items.CRAFTING_TABLE instanceof BlockItem item && item.getBlock()==block);
    }

    static BlockEntity grid(LevelChunk chunk,BlockPos pos,BlockState state) {
        if (chunk.getBlockState(pos)!=state || !matches(state)) return null;
        var entity=chunk.getBlockEntity(pos,LevelChunk.EntityCreationType.CHECK);
        return entity instanceof Container container && !entity.isRemoved() && entity.getBlockPos().equals(pos)
                && entity.getLevel()==chunk.getLevel() && entity.getType().isValid(state)
                && GRID.equals(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(entity.getType()))
                && container.getContainerSize()==9 ? entity : null;
    }
}
