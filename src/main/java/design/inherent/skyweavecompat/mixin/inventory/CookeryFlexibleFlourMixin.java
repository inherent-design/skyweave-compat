/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.inventory;

import com.github.ysbbbbbb.kaleidoscopecookery.crafting.container.StockpotInput;
import com.github.ysbbbbbb.kaleidoscopecookery.crafting.recipe.FlexStockpotRecipe;
import design.inherent.skyweavecompat.inventory.CookeryFlexibleFlour;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "com.github.ysbbbbbb.kaleidoscopecookery.crafting.recipe.FlexStockpotRecipe", remap = false)
abstract class CookeryFlexibleFlourMixin {
    @Inject(method = "matches(Lcom/github/ysbbbbbb/kaleidoscopecookery/crafting/container/StockpotInput;Lnet/minecraft/world/level/Level;)Z", at = @At("RETURN"), cancellable = true)
    private void skyweave$ordinaryFlour(StockpotInput input, Level level, CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ() && CookeryFlexibleFlour.admits((FlexStockpotRecipe) (Object) this, input, level))
            result.setReturnValue(true);
    }
}
