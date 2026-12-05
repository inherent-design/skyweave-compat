package design.inherent.skyweavecompat.mixin.client.input;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.client.input.NativeInputAdmission;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keep Veil's press handling and toggle owner, adding the loader's binding admission. */
@Mixin(targets = "foundry.veil.forge.VeilForgeClientEvents", remap = false)
abstract class VeilEditorInputMixin {
    @WrapOperation(method = "keyPressed", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/KeyMapping;matches(II)Z"), require = 1, allow = 1)
    private static boolean keyboard(KeyMapping binding, int key, int scan, Operation<Boolean> original) {
        return original.call(binding, key, scan) && NativeInputAdmission.active(binding);
    }

    @WrapOperation(method = "mousePressed", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/KeyMapping;matchesMouse(I)Z"), require = 1, allow = 1)
    private static boolean mouse(KeyMapping binding, int button, Operation<Boolean> original) {
        return original.call(binding, button) && NativeInputAdmission.active(binding);
    }
}
