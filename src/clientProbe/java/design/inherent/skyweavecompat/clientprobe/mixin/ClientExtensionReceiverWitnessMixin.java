/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ClientExtensionStartupTrace;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observe the original one-shot receiver; never consumes or registers an event itself. */
@Pseudo
@Mixin(targets = "com.tterrag.registrate.util.OneTimeEventReceiver", remap = false)
abstract class ClientExtensionReceiverWitnessMixin {
    @Inject(method = "accept(Lnet/neoforged/bus/api/Event;)V", at = @At("HEAD"), require = 1, allow = 1)
    private void receiving(@Coerce Object event, CallbackInfo ci) {
        ClientExtensionStartupTrace.receiving(this, event);
    }
}
