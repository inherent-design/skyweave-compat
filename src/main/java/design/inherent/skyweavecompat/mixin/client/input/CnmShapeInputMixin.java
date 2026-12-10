package design.inherent.skyweavecompat.mixin.client.input;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import design.inherent.skyweavecompat.client.input.CnmInput;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.tazer.clutternomore.client.ClutterNoMoreClient", remap = false)
public abstract class CnmShapeInputMixin {
    @Shadow @Final public static KeyMapping SHAPE_KEY;

    @Inject(method = "onKeyInput", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private static void skyweave$worldPress(int key, int action, CallbackInfo callback) {
        if (action == 1 && key == SHAPE_KEY.getKey().getValue() && !CnmInput.allowed(SHAPE_KEY)) callback.cancel();
    }

    @Inject(method = "onKeyPress", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private static void skyweave$screenPress(Screen screen, int key, CallbackInfo callback) {
        if (key == SHAPE_KEY.getKey().getValue() && !CnmInput.allowed(SHAPE_KEY)) callback.cancel();
    }

    @ModifyReturnValue(method = "isShapeKeyPhysicallyDown", at = @At("RETURN"), require = 3, allow = 3)
    private static boolean skyweave$poll(boolean down) {
        return down && CnmInput.allowed(SHAPE_KEY);
    }
}
