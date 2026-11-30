package design.inherent.skyweavecompat.mixin.client.touch;

import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Separate optional access: Touch contacts do not require FWA or its animation feature. */
@Mixin(value = AbstractCauldronBlock.class, remap = false)
public interface TouchCauldronHeightAccess {
    @Invoker("getContentHeight") double skyweave$touchContentHeight(BlockState state);
}
