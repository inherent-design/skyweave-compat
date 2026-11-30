package design.inherent.skyweavecompat.mixin.client.cape;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.client.cape.CapeTorsoOwnership;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(CapeLayer.class)
abstract class CapeLayerScopeMixin extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private CapeLayerScopeMixin(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) { super(parent); }

    @WrapMethod(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V")
    private void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer actor,
                        float limb, float limbAmount, float partial, float age, float yaw, float pitch, Operation<Void> original) {
        CapeTorsoOwnership.render(actor.getUUID(), getParentModel().body, stack,
                () -> original.call(stack, buffers, light, actor, limb, limbAmount, partial, age, yaw, pitch));
    }
}
