package design.inherent.skyweavecompat.mixin.client.input;

import design.inherent.skyweavecompat.client.input.AxiomEditorModifierTap;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyMapping.class)
abstract class AxiomTapReleaseMixin {
    @Inject(method = "releaseAll", at = @At("HEAD"), require = 1, allow = 1)
    private static void release(CallbackInfo callback) { AxiomEditorModifierTap.reset(); }
}
