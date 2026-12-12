/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import design.inherent.skyweavecompat.clientprobe.ExposureInputReview;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(MouseHandler.class)
abstract class ExposureMouseWitnessMixin {
 @WrapOperation(method="lambda$setup$4(JIII)V",at=@At(value="INVOKE",target="Lnet/minecraft/client/MouseHandler;onPress(JIII)V"),require=1,allow=1)
 private void observe(MouseHandler handler,long window,int button,int action,int mods,Operation<Void> original) {ExposureInputReview.mouse(window,button,action,mods); original.call(handler,window,button,action,mods);}
}
