package design.inherent.skyweavecompat.mixin.client.input;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.moulberry.axiom.editor.windows.operations.QuickReplaceWindow", remap = false)
abstract class AxiomQuickReplaceHintMixin {
    @ModifyExpressionValue(method = "renderFromSelector", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
            target = "Lcom/moulberry/axiom/configuration/AxiomConfig$SubcategoryInternal;showQuickReplaceCtrlClickTip:Z"), require = 1, allow = 1)
    private static boolean hint(boolean original) { return false; }
}
