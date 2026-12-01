/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.github.ysbbbbbb.kaleidoscopecookery.client.gui.overlay.SteamerOverlay;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.clientprobe.ClientCookerySteamerPresentation;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SteamerOverlay.class, remap = false)
abstract class SteamerOverlayPresentationMixin {
    @WrapMethod(method = "render")
    private void overlay(GuiGraphics graphics, DeltaTracker delta, Operation<Void> original) {
        ClientCookerySteamerPresentation.overlayEntry(); original.call(graphics, delta);
    }
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;renderFakeItem(Lnet/minecraft/world/item/ItemStack;II)V"), require = 1)
    private void cell(GuiGraphics graphics, ItemStack stack, int x, int y, Operation<Void> original) {
        var before = stack.copy(); original.call(graphics, stack, x, y); ClientCookerySteamerPresentation.overlayItem(stack, x, y); ClientCookerySteamerPresentation.unchanged(before, stack);
    }
}
