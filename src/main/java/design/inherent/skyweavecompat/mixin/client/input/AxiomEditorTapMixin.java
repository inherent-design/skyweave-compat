package design.inherent.skyweavecompat.mixin.client.input;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.client.input.AxiomEditorModifierTap;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Exactly the two editor consumers in the inspected Axiom 6.2.1 tick; other bindings are untouched. */
@Pseudo
@Mixin(targets = "com.moulberry.axiom.ClientEvents", remap = false)
abstract class AxiomEditorTapMixin {
    @Shadow @Final public static KeyMapping toggleEditorUiKeyBind;

    @Inject(method = "lambda$register$22", at = @At("HEAD"), require = 1, allow = 1)
    private static void tick(CallbackInfo callback) { AxiomEditorModifierTap.tick(toggleEditorUiKeyBind); }

    @WrapOperation(method = "lambda$register$22", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/KeyMapping;consumeClick()Z", ordinal = 2), require = 1, allow = 1)
    private static boolean firstEditor(KeyMapping binding, Operation<Boolean> original) {
        return AxiomEditorModifierTap.consume(binding, original.call(binding));
    }

    @WrapOperation(method = "lambda$register$22", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/KeyMapping;consumeClick()Z", ordinal = 7), require = 1, allow = 1)
    private static boolean secondEditor(KeyMapping binding, Operation<Boolean> original) {
        return AxiomEditorModifierTap.consume(binding, original.call(binding));
    }

    @Inject(method = "onJoinOrDisconnect", at = @At("HEAD"), require = 1, allow = 1)
    private static void lifecycle(CallbackInfo callback) { AxiomEditorModifierTap.reset(); }
}
