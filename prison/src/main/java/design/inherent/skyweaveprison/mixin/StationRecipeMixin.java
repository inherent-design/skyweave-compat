/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.mixin;

import design.inherent.skyweaveprison.world.StationUse;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RecipeBookMenu.class)
abstract class StationRecipeMixin {
    @Inject(method="handlePlacement(ZLnet/minecraft/world/item/crafting/RecipeHolder;Lnet/minecraft/server/level/ServerPlayer;)V",
            at=@At("HEAD"),cancellable=true,require=1,allow=1)
    private void prison$recipe(boolean all,RecipeHolder<?> recipe,ServerPlayer actor,CallbackInfo result) {
        if (!StationUse.mayAct((AbstractContainerMenu)(Object)this,actor)) result.cancel();
    }
}
