/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.SwimOwnerTrace;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="net.mehvahdjukaar.amendments.client.TreadingWaterAnimation",remap=false)
abstract class SwimNativePoseWitnessMixin {
    @Shadow public abstract float getAmount(float partial);
    @Inject(method="apply(Lnet/minecraft/client/model/HumanoidModel;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/HumanoidArm;F)V",at=@At("HEAD"),require=1)
    private void before(HumanoidModel<?> model,LivingEntity actor,HumanoidArm arm,float partial,CallbackInfo ci) {SwimOwnerTrace.nativePose("tread-before",actor,model,getAmount(partial));}
    @Inject(method="apply(Lnet/minecraft/client/model/HumanoidModel;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/HumanoidArm;F)V",at=@At("RETURN"),require=1)
    private void after(HumanoidModel<?> model,LivingEntity actor,HumanoidArm arm,float partial,CallbackInfo ci) {SwimOwnerTrace.nativePose("tread-after",actor,model,getAmount(partial));}
}
