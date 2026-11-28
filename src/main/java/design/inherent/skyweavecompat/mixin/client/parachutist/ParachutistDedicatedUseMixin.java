package design.inherent.skyweavecompat.mixin.client.parachutist;

import com.diggydwarff.parachutist.client.ParachutistClient;
import net.neoforged.neoforge.client.event.InputEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leaves the original rebindable deployment key and every other Use listener in charge. */
@Mixin(value = ParachutistClient.class, remap = false)
public abstract class ParachutistDedicatedUseMixin {
    @Inject(method = "mouse", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void skyweave$dedicatedDeployment(InputEvent.InteractionKeyMappingTriggered event, CallbackInfo callback) {
        callback.cancel();
    }
}
