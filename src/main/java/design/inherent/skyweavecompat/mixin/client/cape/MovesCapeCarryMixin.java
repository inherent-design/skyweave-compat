package design.inherent.skyweavecompat.mixin.client.cape;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.client.cape.CapeTorsoOwnership;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "punchymoves.client.render.LegacyTorsoAttachments", remap = false)
abstract class MovesCapeCarryMixin {
    @WrapOperation(method = "cape(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/model/geom/ModelPart;Lnet/minecraft/client/model/geom/ModelPart;ZZLjava/lang/Runnable;)V",
            at = @At(value = "INVOKE", target = "Lpunchymoves/client/render/LegacyTorsoAttachments;body(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/model/geom/ModelPart;Ljava/lang/Runnable;)V", remap = false),
            require = 1, allow = 1, remap = false)
    private static void carry(PoseStack stack, ModelPart body, Runnable draw, Operation<Void> original) {
        var root = new Matrix4f(stack.last().pose()); var normal = new Matrix3f(stack.last().normal());
        original.call(stack, body, (Runnable) () -> CapeTorsoOwnership.carried(stack, body, root, normal, draw));
    }
}
