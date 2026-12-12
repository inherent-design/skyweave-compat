/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client.input;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.client.input.NativeInputAdmission;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Leave screen input, controls releases, and the middle-click fallback with their native owners. */
@Pseudo
@Mixin(targets = "io.github.mortuusars.exposure.client.camera.viewfinder.Viewfinder", remap = false)
abstract class ExposureViewfinderInputMixin {
    @Unique private static boolean skyweave$otherInputOwner() {
        var mc = Minecraft.getInstance();
        return !mc.isWindowActive() || mc.screen != null || mc.getOverlay() != null;
    }

    @Inject(method = "keyPressed(IIII)Z", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void skyweave$screenKeyboard(CallbackInfoReturnable<Boolean> callback) {
        if (skyweave$otherInputOwner()) callback.setReturnValue(false);
    }

    @Inject(method = "mouseClicked(II)Z", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void skyweave$screenMouse(CallbackInfoReturnable<Boolean> callback) {
        if (skyweave$otherInputOwner()) callback.setReturnValue(false);
    }

    @Inject(method = "mouseScrolled(D)Z", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void skyweave$screenScroll(CallbackInfoReturnable<Boolean> callback) {
        if (skyweave$otherInputOwner()) callback.setReturnValue(false);
    }

    @WrapOperation(method = "mouseClicked(II)Z", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/KeyMapping;matchesMouse(I)Z"), require = 2, allow = 2)
    private boolean skyweave$mappedMouse(KeyMapping mapping, int button, Operation<Boolean> original) {
        return original.call(mapping, button) && NativeInputAdmission.active(mapping);
    }
}
