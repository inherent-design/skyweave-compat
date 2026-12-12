/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import design.inherent.skyweavecompat.clientprobe.HoseHudReview;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(targets="com.tiviacz.travelersbackpack.client.screens.HudOverlay",remap=false)
abstract class HoseHudOverlayWitnessMixin {
    @WrapMethod(method="renderOverlay")
    private static void hud(ItemStack stack,Minecraft mc,GuiGraphics gui,Operation<Void> original){var prior=HoseHudReview.enter(stack,mc);try{original.call(stack,mc,gui);HoseHudReview.finishHud();}finally{HoseHudReview.leave(prior);}}
    @WrapOperation(method="renderOverlay",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIIII)V"),require=2,allow=2)
    private static void frame(GuiGraphics gui,ResourceLocation texture,int x,int y,int u,int v,int width,int height,Operation<Void> original){original.call(gui,texture,x,y,u,v,width,height);HoseHudReview.blit(x,y,u,v,width,height);}
}
