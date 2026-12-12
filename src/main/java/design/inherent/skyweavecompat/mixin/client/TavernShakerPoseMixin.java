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

/** Preserve only the active shaker arm; native Moves still owns composition and other providers. */
@Pseudo
@Mixin(targets = "com.github.ysbbbbbb.kaleidoscopetavern.client.animation.ShakerAnimation", remap = false)
public abstract class TavernShakerPoseMixin {
    private static final ResourceLocation SHAKER = ResourceLocation.parse("kaleidoscope_tavern:shaker");

    @WrapMethod(method = "lambda$static$0(Lnet/minecraft/client/model/HumanoidModel;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/HumanoidArm;)V")
    private static void skyweave$nativeShaking(HumanoidModel<?> model, LivingEntity actor, HumanoidArm arm,
            Operation<Void> original) {
        if (!(model instanceof PlayerModel<?>) || !(actor instanceof AbstractClientPlayer player)
                || !player.isUsingItem() || FirstPersonHandRender.active() || BoatRowingPose.sampling()
                || !SHAKER.equals(BuiltInRegistries.ITEM.getKey(player.getUseItem().getItem()))
                || (player.getUsedItemHand() == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite()) != arm) {
            original.call(model, actor, arm); return;
        }
        NativeItemPose.preserve(model, arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm,
                () -> original.call(model, actor, arm));
    }
}
