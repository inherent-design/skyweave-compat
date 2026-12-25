/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.MirrorCaptureFault;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Refuse a capture after its target was cleared. Keep the ordinary compositor and frame budget. */
@Mixin(targets = "design.inherent.reflection.client.VeilMirror", remap = false)
abstract class MirrorCaptureFaultMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private static void mirror$refuse(CallbackInfoReturnable<Object> callback) {
        if (MirrorCaptureFault.refuseOnce()) callback.setReturnValue(null);
    }
}
