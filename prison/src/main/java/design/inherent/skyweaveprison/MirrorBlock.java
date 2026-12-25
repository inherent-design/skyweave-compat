/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Opaque even without a renderer. Only the recessed room face reflects. */
final class MirrorBlock extends Block {
    MirrorBlock(Properties properties) { super(properties); }

    @Override public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        var side = context.getClickedFace();
        return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,
                side.getAxis().isHorizontal() ? side : context.getHorizontalDirection().getOpposite());
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(BlockStateProperties.HORIZONTAL_FACING);
    }
}
