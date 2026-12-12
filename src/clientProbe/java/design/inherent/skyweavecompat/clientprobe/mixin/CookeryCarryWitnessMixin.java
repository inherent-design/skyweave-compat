/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.CookeryCarryReview;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.github.ysbbbbbb.kaleidoscopecookery.client.animation.CustomArmPose", remap = false)
abstract class CookeryCarryWitnessMixin {
    @Inject(method = "lambda$static$0", at = @At("HEAD"), require = 1)
    private static void before(HumanoidModel<?> model, LivingEntity actor, HumanoidArm arm, CallbackInfo ci) { CookeryCarryReview.nativePose("native-before", actor, model, arm); }
    @Inject(method = "lambda$static$0", at = @At("RETURN"), require = 1)
    private static void after(HumanoidModel<?> model, LivingEntity actor, HumanoidArm arm, CallbackInfo ci) { CookeryCarryReview.nativePose("native-after", actor, model, arm); }
}
