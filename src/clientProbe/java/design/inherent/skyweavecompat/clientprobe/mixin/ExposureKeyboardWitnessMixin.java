/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import design.inherent.skyweavecompat.clientprobe.ExposureInputReview;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(KeyboardHandler.class)
abstract class ExposureKeyboardWitnessMixin {
 @WrapOperation(method="lambda$setup$8(JIIII)V",at=@At(value="INVOKE",target="Lnet/minecraft/client/KeyboardHandler;keyPress(JIIII)V"),require=1,allow=1)
 private void observe(KeyboardHandler handler,long window,int key,int scan,int action,int mods,Operation<Void> original) {ExposureInputReview.keyboard(window,key,scan,action,mods); original.call(handler,window,key,scan,action,mods);}
}
