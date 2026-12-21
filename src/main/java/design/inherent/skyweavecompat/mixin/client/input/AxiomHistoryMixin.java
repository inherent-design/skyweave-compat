package design.inherent.skyweavecompat.mixin.client.input;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Slice;

/** Only the two native history-key consumers in Axiom 6.2.1's client tick. */
@Pseudo
@Mixin(targets = "com.moulberry.axiom.ClientEvents", remap = false)
abstract class AxiomHistoryMixin {
    @WrapOperation(method = "lambda$register$22", at = @At(value = "INVOKE",
            target = "Lcom/moulberry/axiom/editor/keybinds/Keybind;isPressed(Z)Z"),
            slice = @Slice(from = @At(value = "FIELD",
                    target = "Lcom/moulberry/axiom/editor/keybinds/Keybinds;UNDO:Lcom/moulberry/axiom/editor/keybinds/Keybind;"),
                    to = @At(value = "FIELD",
                    target = "Lcom/moulberry/axiom/editor/keybinds/Keybinds;COPY_INGAME:Lcom/moulberry/axiom/editor/keybinds/Keybind;")),
            require = 2, allow = 2)
    private static boolean history(@Coerce Object binding, boolean repeat, Operation<Boolean> original) {
        // Always poll first: suppress dispatch, never native press/release bookkeeping.
        boolean pressed = original.call(binding, repeat);
        return pressed && AxiomEditorActiveAccess.skyweave$active();
    }
}
