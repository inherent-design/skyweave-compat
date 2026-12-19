package design.inherent.skyweavecompat.mixin.client.input;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Keep native editor restoration, conflict checks, and errors; omit onboarding hints only. */
@Pseudo
@Mixin(targets = "com.moulberry.axiom.AxiomClient", remap = false)
abstract class AxiomOpeningHintsMixin {
    @ModifyExpressionValue(method = "onAxiomEnabled", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
            target = "Lcom/moulberry/axiom/configuration/AxiomConfig$SubcategoryInternal;shownIntroduction:Z"), require = 1, allow = 1)
    private static boolean introduction(boolean original) { return true; }

    @ModifyExpressionValue(method = "onAxiomEnabled", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
            target = "Lcom/moulberry/axiom/configuration/AxiomConfig$SubcategoryInternal;showOpenConfigTip:Z"), require = 1, allow = 1)
    private static boolean configuration(boolean original) { return false; }

    @ModifyExpressionValue(method = "onAxiomEnabled", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
            target = "Lcom/moulberry/axiom/configuration/AxiomConfig$SubcategoryInternal;showOpenContextMenuTip:Z"), require = 1, allow = 1)
    private static boolean context(boolean original) { return false; }

    @ModifyExpressionValue(method = "onAxiomEnabled", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
            target = "Lcom/moulberry/axiom/configuration/AxiomConfig$SubcategoryInternal;showOpenEditorTip:Z"), require = 1, allow = 1)
    private static boolean editor(boolean original) { return false; }
}
