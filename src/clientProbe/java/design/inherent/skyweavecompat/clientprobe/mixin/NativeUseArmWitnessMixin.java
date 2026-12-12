/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.NativeUseOwnerReview;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class NativeUseArmWitnessMixin {
    @Inject(method="poseRightArm(Lnet/minecraft/world/entity/LivingEntity;)V",at=@At("HEAD"),require=1)
    private void before(LivingEntity actor,CallbackInfo ci) { NativeUseOwnerReview.nativeArm("native-arm-before",actor,(HumanoidModel<?>)(Object)this,true); }
    @Inject(method="poseRightArm(Lnet/minecraft/world/entity/LivingEntity;)V",at=@At("RETURN"),require=1)
    private void after(LivingEntity actor,CallbackInfo ci) { NativeUseOwnerReview.nativeArm("native-arm-after",actor,(HumanoidModel<?>)(Object)this,true); }
    @Inject(method="poseLeftArm(Lnet/minecraft/world/entity/LivingEntity;)V",at=@At("HEAD"),require=1)
    private void leftBefore(LivingEntity actor,CallbackInfo ci) { NativeUseOwnerReview.nativeArm("native-arm-before",actor,(HumanoidModel<?>)(Object)this,false); }
    @Inject(method="poseLeftArm(Lnet/minecraft/world/entity/LivingEntity;)V",at=@At("RETURN"),require=1)
    private void leftAfter(LivingEntity actor,CallbackInfo ci) { NativeUseOwnerReview.nativeArm("native-arm-after",actor,(HumanoidModel<?>)(Object)this,false); }
}
