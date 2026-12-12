/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import design.inherent.skyweavecompat.clientprobe.HoseSpecialistReview;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(targets="com.tiviacz.travelersbackpack.client.screens.RadialToolsOverlay",remap=false)
abstract class HoseRadialWitnessMixin {
    @Inject(method="renderRadial",at=@At("RETURN"),require=1)
    private static void drawn(GuiGraphics graphics,ItemStack pack,ItemStack held,NonNullList<ItemStack> menu,boolean add,int cx,int cy,int mx,int my,float partial,float progress,CallbackInfoReturnable<Integer> cir){HoseSpecialistReview.radial(cx,cy,mx,my,cir.getReturnValue());}
}
