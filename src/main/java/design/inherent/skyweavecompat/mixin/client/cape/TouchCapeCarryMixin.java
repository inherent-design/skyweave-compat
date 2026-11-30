package design.inherent.skyweavecompat.mixin.client.cape;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.client.cape.CapeTorsoOwnership;
import java.util.UUID;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "strm.touchnmotion.cape.CapeAndElytra", remap = false)
abstract class TouchCapeCarryMixin {
    @WrapMethod(method = "keep(Ljava/util/UUID;Lorg/joml/Matrix4f;Lnet/minecraft/client/model/geom/ModelPart;)V", remap = false)
    private static void keep(UUID actor, Matrix4f before, ModelPart after, Operation<Void> original) {
        CapeTorsoOwnership.remember(actor, after, () -> original.call(actor, before, after));
    }

    @Inject(method = "beginLayer(Lcom/mojang/blaze3d/vertex/PoseStack;Ljava/util/UUID;)Z", at = @At("HEAD"), cancellable = true, require = 1, allow = 1, remap = false)
    private static void begin(PoseStack stack, UUID actor, CallbackInfoReturnable<Boolean> result) {
        if (CapeTorsoOwnership.suppresses(stack, actor)) result.setReturnValue(false);
    }
}
