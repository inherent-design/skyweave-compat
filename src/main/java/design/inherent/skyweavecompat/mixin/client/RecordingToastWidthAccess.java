package design.inherent.skyweavecompat.mixin.client;

import net.minecraft.client.gui.components.toasts.SystemToast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Called only for Flashback's recording token, using the native constructor's current size. */
@Mixin(value = SystemToast.class, remap = false)
public interface RecordingToastWidthAccess {
    @Mutable @Accessor("width") void skyweave$recordingToastWidth(int width);
}
