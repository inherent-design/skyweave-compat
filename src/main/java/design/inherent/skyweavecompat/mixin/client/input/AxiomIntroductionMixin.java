package design.inherent.skyweavecompat.mixin.client.input;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Skip the automatic introduction without writing Axiom's saved acknowledgement. */
@Pseudo
@Mixin(targets = "com.moulberry.axiom.ClientEvents", remap = false)
abstract class AxiomIntroductionMixin {
    @ModifyExpressionValue(method = "lambda$register$22", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
            target = "Lcom/moulberry/axiom/configuration/AxiomConfig$SubcategoryInternal;shownIntroduction:Z"), require = 1, allow = 1)
    private static boolean introduction(boolean original) { return true; }
}
