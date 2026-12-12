/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import design.inherent.skyweavecompat.clientprobe.ExposureCameraReview;
import design.inherent.skyweavecompat.clientprobe.ExposurePhotoReview;
import design.inherent.skyweavecompat.clientprobe.ExposureInputReview;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Pseudo
@Mixin(targets = "io.github.mortuusars.exposure.world.item.camera.CameraItem", remap = false)
abstract class ExposureUseWitnessMixin {
    @Shadow public abstract long getLastActionTime(ItemStack stack);
    @Inject(method = "use", at = @At("HEAD"), require = 1)
    private void before(Level level, Player actor, InteractionHand hand, CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) { ExposureCameraReview.nativeUse("entry", actor, hand, "pending"); ExposurePhotoReview.nativeUse("entry", actor, hand, "pending"); }
    @Inject(method = "use", at = @At("RETURN"), require = 1)
    private void after(Level level, Player actor, InteractionHand hand, CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) { ExposureCameraReview.nativeUse("return", actor, hand, cir.getReturnValue().getResult().toString()); ExposurePhotoReview.nativeUse("return", actor, hand, cir.getReturnValue().getResult().toString()); ExposureInputReview.nativeUse("return", actor, hand, cir.getReturnValue().getResult().toString()); }
    @Inject(method = "actionPerformed", at = @At("HEAD"), require = 1)
    private void actionBefore(ItemStack stack, @Coerce Object holder, CallbackInfo ci) { ExposureCameraReview.nativeAction("entry", holder, stack, getLastActionTime(stack)); }
    @Inject(method = "actionPerformed", at = @At("RETURN"), require = 1)
    private void actionAfter(ItemStack stack, @Coerce Object holder, CallbackInfo ci) { ExposureCameraReview.nativeAction("return", holder, stack, getLastActionTime(stack)); ExposurePhotoReview.nativeAction("return", holder, stack, getLastActionTime(stack)); ExposureInputReview.nativeAction("return", holder, stack, getLastActionTime(stack)); }
}
