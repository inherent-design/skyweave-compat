/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import design.inherent.skyweavecompat.clientprobe.ExposureCameraReview;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Pseudo
@Mixin(targets = "io.github.mortuusars.exposure.client.animation.CameraPoses", remap = false)
abstract class ExposureCameraWitnessMixin {
    @Inject(method = "applyHolding", at = @At("HEAD"), require = 1)
    private void holdingBefore(HumanoidModel<?> model, LivingEntity actor, HumanoidArm arm, CallbackInfo ci) { ExposureCameraReview.nativePose("native-before", "holding", actor, model); }
    @Inject(method = "applyHolding", at = @At("RETURN"), require = 1)
    private void holdingAfter(HumanoidModel<?> model, LivingEntity actor, HumanoidArm arm, CallbackInfo ci) { ExposureCameraReview.nativePose("native-after", "holding", actor, model); }
    @Inject(method = "applySelfie", at = @At("HEAD"), require = 1)
    private void selfieBefore(HumanoidModel<?> model, LivingEntity actor, HumanoidArm arm, boolean assisted, CallbackInfo ci) { ExposureCameraReview.nativePose("native-before", "selfie", actor, model); }
    @Inject(method = "applySelfie", at = @At("RETURN"), require = 1)
    private void selfieAfter(HumanoidModel<?> model, LivingEntity actor, HumanoidArm arm, boolean assisted, CallbackInfo ci) { ExposureCameraReview.nativePose("native-after", "selfie", actor, model); }
}
