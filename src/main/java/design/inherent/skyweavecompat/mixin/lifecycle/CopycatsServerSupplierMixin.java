package design.inherent.skyweavecompat.mixin.lifecycle;

import com.copycatsplus.copycats.utility.LogicalSidedProvider;
import java.lang.ref.WeakReference;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Preserve the native starting-server value without retaining its event after shutdown. */
@Pseudo
@Mixin(targets = "com.copycatsplus.copycats.neoforge.CopycatsImpl", remap = false)
abstract class CopycatsServerSupplierMixin {
    @Inject(method = "serverStarting", at = @At("RETURN"), require = 1)
    private void skyweave$weakServerSupplier(ServerStartingEvent event, CallbackInfo ci) {
        var reference = new WeakReference<>(event.getServer());
        LogicalSidedProvider.setServer(reference::get);
    }
}
