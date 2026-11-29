/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client;

import com.diggydwarff.parachutist.client.ParachutistClient;
import net.neoforged.neoforge.client.event.InputEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Remove only the native Sneak + Use shortcut; keep H, roll, tick and ordinary Use intact. */
@Mixin(value = ParachutistClient.class, remap = false)
public abstract class ParachutistControlsMixin {
    @Inject(method = "mouse", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void skyweave$dedicatedDeployment(InputEvent.InteractionKeyMappingTriggered event, CallbackInfo callback) {
        // Cancel the provider's shortcut method, not the input event or another action owner.
        callback.cancel();
    }
}
