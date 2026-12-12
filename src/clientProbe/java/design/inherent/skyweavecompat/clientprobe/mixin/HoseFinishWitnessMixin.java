/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import design.inherent.skyweavecompat.clientprobe.HoseSpecialistReview;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(targets="com.tiviacz.travelersbackpack.items.HoseItem",remap=false)
abstract class HoseFinishWitnessMixin {
    @Inject(method="finishUsingItem",at=@At("HEAD"),require=1)
    private void finished(ItemStack stack,Level level,LivingEntity actor,CallbackInfoReturnable<ItemStack> cir){HoseSpecialistReview.finished(stack,level,actor);design.inherent.skyweavecompat.clientprobe.HoseHudReview.finished(stack,level,actor);}
}
