/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.client.AerialPoseContext;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keep the original pose/arm callbacks, with no walking input during native suspension. */
@Mixin(HumanoidModel.class)
abstract class AerialBodyPoseMixin {
    @WrapMethod(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V")
    private void skyweave$suspendedBase(LivingEntity actor, float limbSwing, float limbSpeed, float age,
            float headYaw, float headPitch, Operation<Void> original) {
        boolean suspended = (Object)this instanceof PlayerModel<?> && actor instanceof AbstractClientPlayer player
                && AerialPoseContext.suspended(player);
        original.call(actor, limbSwing, suspended ? 0f : limbSpeed, age, headYaw, headPitch);
    }

    @WrapOperation(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getFallFlyingTicks()I"), require = 1)
    private int skyweave$canopyHead(LivingEntity actor, Operation<Integer> original) {
        int ticks = original.call(actor);
        return actor instanceof AbstractClientPlayer player && AerialPoseContext.canopy(player) ? 0 : ticks;
    }
}
