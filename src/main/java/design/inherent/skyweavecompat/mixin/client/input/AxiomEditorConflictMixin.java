package design.inherent.skyweavecompat.mixin.client.input;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.client.input.AxiomEditorModifierTap;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Keep native duplicate-key errors; omit only modifier overlaps resolved by the selected tap adapter. */
@Pseudo
@Mixin(targets = "com.moulberry.axiom.AxiomClient", remap = false)
abstract class AxiomEditorConflictMixin {
    @WrapOperation(method = "getEditorUiKeybindConflicts", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/KeyMapping;same(Lnet/minecraft/client/KeyMapping;)Z"), require = 1, allow = 1)
    private static boolean conflict(KeyMapping editor, KeyMapping other, Operation<Boolean> original) {
        return original.call(editor, other) && !AxiomEditorModifierTap.resolvedModifierOverlap(editor, other);
    }
}
