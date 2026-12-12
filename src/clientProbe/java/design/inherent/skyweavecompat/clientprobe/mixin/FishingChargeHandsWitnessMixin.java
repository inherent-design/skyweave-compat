/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.clientprobe.FishingChargeReview;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Pseudo
@Mixin(targets="com.pockyl.handson_fishing.client.rod.RodHands",remap=false)
abstract class FishingChargeHandsWitnessMixin {
    @Inject(method="applyForgeHandTransform",at=@At("RETURN"),require=1)
    private void returned(PoseStack matrix,LocalPlayer actor,HumanoidArm arm,ItemStack item,float partial,float equip,float swing,CallbackInfoReturnable<Boolean> ci){FishingChargeReview.firstPerson(actor,partial,matrix,ci.getReturnValue());}
}
