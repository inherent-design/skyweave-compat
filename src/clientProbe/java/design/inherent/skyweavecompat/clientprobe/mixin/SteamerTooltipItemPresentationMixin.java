/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.github.ysbbbbbb.kaleidoscopecookery.item.SteamerItem;
import design.inherent.skyweavecompat.clientprobe.ClientCookerySteamerPresentation;
import java.util.Optional;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SteamerItem.class, remap = false)
abstract class SteamerTooltipItemPresentationMixin {
    @Inject(method = "getTooltipImage", at = @At("RETURN"), require = 1)
    private void image(ItemStack stack, CallbackInfoReturnable<Optional<TooltipComponent>> result) { ClientCookerySteamerPresentation.tooltipItemQuery(stack, result.getReturnValue().isPresent()); }
}
