/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.mixin;

import design.inherent.skyweaveprison.world.StationUse;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The selected provider declares its own validity check. Its result can
 * still veto any action after the station check succeeds. */
@Pseudo
@Mixin(targets="fuzs.visualworkbench.world.inventory.VisualCraftingMenu",remap=false)
abstract class WorkbenchMenuMixin {
    @Inject(method="stillValid(Lnet/minecraft/world/entity/player/Player;)Z",
            at=@At("HEAD"),cancellable=true,require=1,allow=1)
    private void prison$workbenchValid(Player actor,CallbackInfoReturnable<Boolean> result) {
        if (!StationUse.permits((AbstractContainerMenu)(Object)this,actor)) result.setReturnValue(false);
    }

    // Inherited implementations have mandatory guards on CraftingMenu and
    // RecipeBookMenu. Apply these additional guards only to local overrides.
    @Inject(method="quickMoveStack(Lnet/minecraft/world/entity/player/Player;I)Lnet/minecraft/world/item/ItemStack;",
            at=@At("HEAD"),cancellable=true,require=0,expect=0,allow=1)
    private void prison$workbenchMove(Player actor,int slot,CallbackInfoReturnable<ItemStack> result) {
        if (!StationUse.mayAct((AbstractContainerMenu)(Object)this,actor)) result.setReturnValue(ItemStack.EMPTY);
    }

    @Inject(method="handlePlacement(ZLnet/minecraft/world/item/crafting/RecipeHolder;Lnet/minecraft/server/level/ServerPlayer;)V",
            at=@At("HEAD"),cancellable=true,require=0,expect=0,allow=1)
    private void prison$workbenchRecipe(boolean all,RecipeHolder<?> recipe,ServerPlayer actor,CallbackInfo result) {
        if (!StationUse.mayAct((AbstractContainerMenu)(Object)this,actor)) result.cancel();
    }
}
