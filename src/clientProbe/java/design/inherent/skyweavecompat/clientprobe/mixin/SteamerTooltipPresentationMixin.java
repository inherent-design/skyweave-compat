/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.github.ysbbbbbb.kaleidoscopecookery.client.tooltip.ClientItemContainerTooltip;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.clientprobe.ClientCookerySteamerPresentation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ClientItemContainerTooltip.class, remap = false)
abstract class SteamerTooltipPresentationMixin {
    @Shadow @Final private NonNullList<ItemStack> items;
    @WrapMethod(method = "renderImage")
    private void image(Font font, int x, int y, GuiGraphics graphics, Operation<Void> original) {
        var previous = ClientCookerySteamerPresentation.beginTooltip(x, y, items.size());
        try { original.call(font, x, y, graphics); } finally { ClientCookerySteamerPresentation.endTooltip(previous); }
    }
    @WrapOperation(method = "renderImage", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;renderFakeItem(Lnet/minecraft/world/item/ItemStack;II)V"), require = 1)
    private void cell(GuiGraphics graphics, ItemStack stack, int x, int y, Operation<Void> original) {
        var before = stack.copy(); original.call(graphics, stack, x, y); ClientCookerySteamerPresentation.tooltipCell(stack, x, y); ClientCookerySteamerPresentation.unchanged(before, stack);
    }
    @WrapOperation(method = "renderImage", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)I"), require = 1)
    private int empty(GuiGraphics graphics, Font font, Component text, int x, int y, int color, Operation<Integer> original) {
        int result = original.call(graphics, font, text, x, y, color); ClientCookerySteamerPresentation.emptyText(text); return result;
    }
}
