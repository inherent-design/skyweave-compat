/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.clientprobe.ShieldSpecialistReview;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class ShieldBlockContainerWitnessMixin {
    @WrapOperation(method="hurt",at=@At(value="INVOKE",target="Lnet/neoforged/neoforge/common/damagesource/DamageContainer;setBlockedDamage(Lnet/neoforged/neoforge/event/entity/living/LivingShieldBlockEvent;)V"),require=1,allow=1)
    private void applied(DamageContainer container,LivingShieldBlockEvent event,Operation<Void> original){
        float remaining=container.getNewDamage(),blocked=event.getBlockedDamage();original.call(container,event);
        ShieldSpecialistReview.blockApplied(event,container,remaining,blocked);
    }
}
