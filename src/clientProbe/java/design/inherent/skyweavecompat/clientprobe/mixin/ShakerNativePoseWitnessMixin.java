/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ShakerOwnerReview;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.github.ysbbbbbb.kaleidoscopetavern.client.animation.ShakerAnimation", remap = false)
abstract class ShakerNativePoseWitnessMixin {
    @Inject(method = "lambda$static$0", at = @At("HEAD"), require = 1)
    private static void before(HumanoidModel<?> model, LivingEntity actor, HumanoidArm arm, CallbackInfo ci) { ShakerOwnerReview.pose("native-before", actor, model); }
    @Inject(method = "lambda$static$0", at = @At("RETURN"), require = 1)
    private static void after(HumanoidModel<?> model, LivingEntity actor, HumanoidArm arm, CallbackInfo ci) { ShakerOwnerReview.pose("native-after", actor, model); }
}
