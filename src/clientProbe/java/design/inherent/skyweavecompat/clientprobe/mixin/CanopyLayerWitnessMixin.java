/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.diggydwarff.parachutist.client.ParachuteLayer;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.clientprobe.ClientCanopyPresentation;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=ParachuteLayer.class,remap=false)
abstract class CanopyLayerWitnessMixin {
    @Shadow @Final private ModelPart pack;
    @Shadow @Final private ModelPart packDetails;
    @Shadow @Final private ModelPart harness;
    @Shadow @Final private ModelPart canopy;
    @Shadow @Final private ModelPart lines;
    @Shadow @Final private ModelPart pilot;
    @Shadow @Final private ModelPart bridle;
    @Inject(method="render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V",at=@At("HEAD"),require=1)
    private void before(PoseStack pose,MultiBufferSource buffers,int light,AbstractClientPlayer player,float a,float b,float c,float d,float e,float f,CallbackInfo ci){
        ClientCanopyPresentation.begin(this,player,Map.of("pack",pack,"packDetails",packDetails,"harness",harness,"canopy",canopy,"lines",lines,"pilot",pilot,"bridle",bridle));
    }
    @Inject(method="render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V",at=@At("RETURN"),require=1)
    private void after(PoseStack pose,MultiBufferSource buffers,int light,AbstractClientPlayer player,float a,float b,float c,float d,float e,float f,CallbackInfo ci){ClientCanopyPresentation.end(player);}
}
