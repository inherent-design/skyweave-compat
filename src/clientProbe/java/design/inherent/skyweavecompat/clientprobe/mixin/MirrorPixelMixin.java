/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.MirrorPixels;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "design.inherent.reflection.client.MirrorSurface", remap = false)
abstract class MirrorPixelMixin {
    @Inject(method = "draw", at = @At("HEAD"), require = 1)
    private static void mirror$before(CallbackInfo ci) { MirrorPixels.before(); }

    @Inject(method = "draw", at = @At("RETURN"), require = 1)
    private static void mirror$after(CallbackInfo ci) { MirrorPixels.after(); }
}
