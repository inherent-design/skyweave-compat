package design.inherent.skyweavecompat.mixin.client.touch;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import strm.touchnmotion.interaction.EntityStates;

/** Read the current provider-owned state; never create a second interaction lifetime. */
@Mixin(targets = "strm.touchnmotion.blockuse.BlockUse", remap = false)
public interface TouchBlockUseStatesAccess {
    @Accessor("STATES")
    static EntityStates<?> skyweave$states() { throw new AssertionError(); }
}
