package design.inherent.skyweavecompat.rendering.cape;

import design.inherent.skyweavecompat.client.cape.CapeFrameClock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "strm.touchnmotion.cape.CapeAndElytra", remap = false)
abstract class CapeClockMixin {
    @Redirect(method = {"keep", "carried"}, at = @At(value = "INVOKE",
            target = "Ltraben/entity_model_features/models/animation/state/EMFState;getFrameCounter()F"), require = 2, allow = 2, remap = false)
    private static float frame() { return CapeFrameClock.frame; }
}
