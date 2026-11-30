package design.inherent.skyweavecompat.mixin.client.fwa;

import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Dispatches to the actual vanilla or Amendments content-height implementation. */
@Mixin(value = AbstractCauldronBlock.class, remap = false)
public interface CauldronHeightAccess {
    @Invoker("getContentHeight") double skyweave$contentHeight(BlockState state);
}
