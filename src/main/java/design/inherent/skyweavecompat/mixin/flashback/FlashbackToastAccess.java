package design.inherent.skyweavecompat.mixin.flashback;

import net.minecraft.client.gui.components.toasts.SystemToast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Typed access after Connector mapping; compile-time core metadata uses intermediary MC names. */
@Pseudo
@Mixin(targets = "com.moulberry.flashback.FlashbackSystemToasts", remap = false)
public interface FlashbackToastAccess {
    @Accessor("RECORDING_TOAST")
    static SystemToast.SystemToastId skyweave$recordingToastId() { throw new AssertionError("Mixin accessor"); }
}
