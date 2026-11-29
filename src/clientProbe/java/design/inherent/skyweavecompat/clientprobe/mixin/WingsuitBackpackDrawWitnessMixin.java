/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.clientprobe.ClientWingsuitPresentation;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="com.tiviacz.travelersbackpack.client.renderer.BackpackLayer",remap=false)
abstract class WingsuitBackpackDrawWitnessMixin {
    @Inject(method="renderBackpackLayer",at=@At(value="INVOKE",target="Lcom/tiviacz/travelersbackpack/client/model/BackpackModel;render(Lcom/mojang/blaze3d/vertex/PoseStack;ILnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/item/ItemStack;)V",shift=At.Shift.AFTER),require=1,allow=1)
    private static void after(HumanoidModel<?> model,PoseStack pose,MultiBufferSource buffers,int light,LivingEntity actor,ItemStack stack,CallbackInfo callback){ClientWingsuitPresentation.equipmentLayer("backpack",actor,pose);}
}
