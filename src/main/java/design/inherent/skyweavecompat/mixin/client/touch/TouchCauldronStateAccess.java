package design.inherent.skyweavecompat.mixin.client.touch;

import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import strm.touchnmotion.blockuse.BlockTarget;

/** Read the native target and gesture lifetime; do not maintain a second action clock. */
@Mixin(targets = "strm.touchnmotion.blockuse.BlockUse$State", remap = false)
public interface TouchCauldronStateAccess {
    @Accessor("pos") BlockPos skyweave$position();
    @Accessor("target") BlockTarget skyweave$target();
    @Accessor("gesture") BlockTarget.Gesture skyweave$gesture();
}
