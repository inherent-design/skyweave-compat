/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ClientWingsuitPresentation;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class WingsuitYawModelWitnessMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"), require = 1)
    private void before(LivingEntity entity, float swing, float amount, float age, float headYaw, float pitch, CallbackInfo callback) {
        if (entity instanceof AbstractClientPlayer actor)
            ClientWingsuitPresentation.yawSource("humanoid-setup-argument", actor, null, age - actor.tickCount, headYaw);
    }
}
