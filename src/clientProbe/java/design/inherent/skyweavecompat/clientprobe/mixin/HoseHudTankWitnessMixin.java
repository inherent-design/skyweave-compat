/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.clientprobe.HoseHudReview;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
@Mixin(targets="com.tiviacz.travelersbackpack.client.screens.AnimatedTank",remap=false)
abstract class HoseHudTankWitnessMixin {
    @WrapMethod(method="render")
    private void tank(GuiGraphics gui,FluidStack fluid,int amount,int capacity,int x,int y,int height,int width,Operation<Void> original){original.call(gui,fluid,amount,capacity,x,y,height,width);HoseHudReview.tank(this,fluid,amount,capacity,x,y,height,width);}
}
