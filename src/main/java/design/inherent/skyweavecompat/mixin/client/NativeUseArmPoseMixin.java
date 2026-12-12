/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import design.inherent.skyweavecompat.client.NativeItemPose;
import design.inherent.skyweavecompat.client.NativeUseArmPolicy;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import punchymoves.client.render.BoatRowingPose;
import punchymoves.client.render.FirstPersonHandRender;

/** Journal the original narrow arm callback, preserving Moves' body placement and other actions. */
@Mixin(HumanoidModel.class)
abstract class NativeUseArmPoseMixin {
    private static final ResourceLocation UMBRELLA = ResourceLocation.parse("artifacts:umbrella");

    @WrapMethod(method = "poseRightArm(Lnet/minecraft/world/entity/LivingEntity;)V")
    private void skyweave$rightArm(LivingEntity actor, Operation<Void> original) {
        var model = (HumanoidModel<?>) (Object) this;
        if (!skyweave$preserve(model, actor, HumanoidArm.RIGHT)) { original.call(actor); return; }
        NativeItemPose.preserve(model, model.rightArm, () -> original.call(actor));
    }

    @WrapMethod(method = "poseLeftArm(Lnet/minecraft/world/entity/LivingEntity;)V")
    private void skyweave$leftArm(LivingEntity actor, Operation<Void> original) {
        var model = (HumanoidModel<?>) (Object) this;
        if (!skyweave$preserve(model, actor, HumanoidArm.LEFT)) { original.call(actor); return; }
        NativeItemPose.preserve(model, model.leftArm, () -> original.call(actor));
    }

    private static boolean skyweave$preserve(HumanoidModel<?> model, LivingEntity actor, HumanoidArm arm) {
        if (!(model instanceof PlayerModel<?>) || !(actor instanceof AbstractClientPlayer player)
                || FirstPersonHandRender.active() || BoatRowingPose.sampling()
                || player.isSwimming() || player.getSwimAmount(1f) > 0 || player.isFallFlying()
                || player.isAutoSpinAttack()) return false;
        var pose = arm == HumanoidArm.RIGHT ? model.rightArmPose : model.leftArmPose;
        if (OptionalIntegrations.enabled(Feature.MOVES_NATIVE_USE_ARMS)
                && NativeUseArmPolicy.activeUse(pose, player.isUsingItem(), player.getMainArm(),
                        player.isUsingItem() ? player.getUsedItemHand() : null, arm)) return true;
        var hand = arm == player.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        return OptionalIntegrations.enabled(Feature.MOVES_UMBRELLA_POSE)
                && pose == HumanoidModel.ArmPose.THROW_SPEAR
                && UMBRELLA.equals(BuiltInRegistries.ITEM.getKey(player.getItemInHand(hand).getItem()));
    }
}
