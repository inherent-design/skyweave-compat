package design.inherent.skyweavecompat.mixin.client.input;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.client.input.AxiomEditorModifierTap;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(MouseHandler.class)
abstract class AxiomTapMouseMixin {
    @WrapMethod(method = "onPress")
    private void press(long window, int button, int action, int modifiers, Operation<Void> original) {
        original.call(window, button, action, modifiers);
        AxiomEditorModifierTap.mouse(window, button, action);
    }
    @WrapMethod(method = "onScroll")
    private void scroll(long window, double x, double y, Operation<Void> original) {
        original.call(window, x, y);
        AxiomEditorModifierTap.scroll(window, x, y);
    }
}
