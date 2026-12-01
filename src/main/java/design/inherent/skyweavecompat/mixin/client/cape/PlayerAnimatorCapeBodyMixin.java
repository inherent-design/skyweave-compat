package design.inherent.skyweavecompat.mixin.client.cape;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.client.cape.CapeTorsoOwnership;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Retain PAL bend and cloth; only omit its body basis when the native Moves carry proves it. */
@Mixin(value = CapeLayer.class, priority = 1500)
abstract class PlayerAnimatorCapeBodyMixin {
    @WrapOperation(method = "@skyweave:palcapebody(body)", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V", ordinal = 0), require = 1, allow = 1, remap = false)
    private void bodyPosition(PoseStack stack, float x, float y, float z, Operation<Void> original,
                              @Local(argsOnly = true) AbstractClientPlayer actor) {
        if (!CapeTorsoOwnership.carries(stack, actor.getUUID())) original.call(stack, x, y, z);
    }

    @WrapOperation(method = "@skyweave:palcapebody(body)", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionf;)V", ordinal = 0), require = 1, allow = 1, remap = false)
    private void bodyRotation(PoseStack stack, Quaternionf rotation, Operation<Void> original,
                              @Local(argsOnly = true) AbstractClientPlayer actor) {
        if (!CapeTorsoOwnership.carries(stack, actor.getUUID())) original.call(stack, rotation);
    }
}
