/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.client.NativeItemPose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import punchymoves.client.render.BoatRowingPose;
import punchymoves.client.render.FirstPersonHandRender;

/** Classify Exposure's original selfie-arm callback through Moves' native pose journal. */
@Pseudo
@Mixin(targets = "io.github.mortuusars.exposure.client.animation.CameraPoses", remap = false)
public abstract class ExposureSelfiePoseMixin {
    @WrapMethod(method = "applySelfie(Lnet/minecraft/client/model/HumanoidModel;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/HumanoidArm;Z)V")
    private void skyweave$nativeSelfie(HumanoidModel<?> model, LivingEntity actor, HumanoidArm arm,
            boolean assisted, Operation<Void> original) {
        if (!(model instanceof PlayerModel<?>) || !(actor instanceof AbstractClientPlayer)
                || FirstPersonHandRender.active() || BoatRowingPose.sampling()) {
            original.call(model, actor, arm, assisted); return;
        }
        NativeItemPose.preserve(model, arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm,
                () -> original.call(model, actor, arm, assisted));
    }
}
