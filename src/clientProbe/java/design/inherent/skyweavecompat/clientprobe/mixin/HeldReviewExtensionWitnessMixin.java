/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.clientprobe.ClientHeldReviewProbe;
import design.inherent.skyweavecompat.clientprobe.HeldAttachmentTrace;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Pseudo
@Mixin(targets = {"net.mehvahdjukaar.amendments.client.renderers.LanternRendererExtension",
        "net.mehvahdjukaar.amendments.client.renderers.TorchRendererExtension"}, remap = false)
abstract class HeldReviewExtensionWitnessMixin {
    @WrapMethod(method = "renderThirdPersonItem")
    private void scopedThird(EntityModel<?> model, LivingEntity actor, ItemStack stack, HumanoidArm arm,
            PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original) {
        Object token = HeldAttachmentTrace.begin(model, actor, stack, arm, pose);
        boolean returned = false;
        try { original.call(model, actor, stack, arm, pose, buffers, light); returned = true; }
        finally { HeldAttachmentTrace.end(token, returned); }
    }

    @Inject(method = "renderThirdPersonItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/ArmedModel;translateToHand(Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V",
            shift = At.Shift.AFTER), require = 1, allow = 1)
    private void nativeHand(EntityModel<?> model, LivingEntity actor, ItemStack stack, HumanoidArm arm,
            PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        HeldAttachmentTrace.afterNativeHand(pose);
    }

    @Inject(method = "renderThirdPersonItem", at = @At("RETURN"), require = 1)
    private void third(EntityModel<?> model, LivingEntity actor, ItemStack stack, HumanoidArm arm,
            PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        ClientHeldReviewProbe.trace("Amendments third-person extension RETURN", actor, stack, pose, model);
    }

    @Inject(method = "renderFirstPersonItem", at = @At("RETURN"), require = 1)
    private void first(AbstractClientPlayer actor, ItemStack stack, InteractionHand hand, HumanoidArm arm,
            PoseStack pose, float partial, float pitch, float swing, float equip, MultiBufferSource buffers,
            int light, ItemInHandRenderer renderer, CallbackInfoReturnable<Boolean> ci) {
        ClientHeldReviewProbe.trace("Amendments first-person extension RETURN " + ci.getReturnValue(), actor, stack, pose, null);
    }
}
