/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.client.NativeItemPose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import punchymoves.client.render.BoatRowingPose;
import punchymoves.client.render.FirstPersonHandRender;

/** Retain the native passive ham carry channels, leaving actions and first-person rendering native. */
@Pseudo
@Mixin(targets = "com.github.ysbbbbbb.kaleidoscopecookery.client.animation.CustomArmPose", remap = false)
public abstract class CookeryCarryPoseMixin {
    private static final ResourceLocation HAM = ResourceLocation.parse("kaleidoscope_cookery:cold_cut_ham_slices");

    @WrapMethod(method = "lambda$static$0(Lnet/minecraft/client/model/HumanoidModel;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/HumanoidArm;)V")
    private static void skyweave$nativeCarry(HumanoidModel<?> model, LivingEntity actor, HumanoidArm arm,
            Operation<Void> original) {
        if (!(model instanceof PlayerModel<?>) || !(actor instanceof AbstractClientPlayer player)
                || player.isUsingItem() || player.swinging || FirstPersonHandRender.active() || BoatRowingPose.sampling()
                || !HAM.equals(BuiltInRegistries.ITEM.getKey(player.getItemInHand(
                        arm == player.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND).getItem()))) {
            original.call(model, actor, arm); return;
        }
        NativeItemPose.preserve(model, arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm,
                () -> original.call(model, actor, arm));
    }
}
