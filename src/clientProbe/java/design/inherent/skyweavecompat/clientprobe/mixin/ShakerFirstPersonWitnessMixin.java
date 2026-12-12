/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.clientprobe.ShakerOwnerReview;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Observe the original native extension return without changing its transform or decision. */
@Pseudo
@Mixin(targets = "com.github.ysbbbbbb.kaleidoscopetavern.client.animation.ShakerAnimation$ShakerExtensions", remap = false)
abstract class ShakerFirstPersonWitnessMixin {
    @Inject(method = "applyForgeHandTransform", at = @At("RETURN"), require = 1)
    private void returned(PoseStack matrix, LocalPlayer actor, HumanoidArm arm, ItemStack stack,
            float partial, float equip, float swing, CallbackInfoReturnable<Boolean> ci) {
        ShakerOwnerReview.firstPerson(actor, arm, matrix, ci.getReturnValue());
    }
}
