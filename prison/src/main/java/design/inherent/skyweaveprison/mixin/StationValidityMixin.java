/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweaveprison.world.StationUse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keep the native validity check, including its inventory and distance rules.
 * Reject a revoked claim even when identical workstation blocks were swapped. */
@Mixin({CraftingMenu.class,LoomMenu.class,ItemCombinerMenu.class,AbstractFurnaceMenu.class,ChestMenu.class,ShulkerBoxMenu.class})
abstract class StationValidityMixin {
    @Inject(method="stillValid(Lnet/minecraft/world/entity/player/Player;)Z",at=@At("HEAD"),cancellable=true,require=1)
    private void prison$valid(Player actor,CallbackInfoReturnable<Boolean> result) {
        if (!StationUse.permits((AbstractContainerMenu)(Object)this,actor)) result.setReturnValue(false);
    }

    @WrapMethod(method="quickMoveStack(Lnet/minecraft/world/entity/player/Player;I)Lnet/minecraft/world/item/ItemStack;",
            require=1,allow=1)
    private ItemStack prison$move(Player actor,int slot,Operation<ItemStack> original) {
        var menu=(AbstractContainerMenu)(Object)this;
        var station=((StationUse.BoundMenu)menu).prison$station();
        if (station!=null) {
            if (!StationUse.mayAct(menu,actor)) return ItemStack.EMPTY;
            if (menu instanceof AnvilMenu && slot==2)
                return station.anvilClick(()->original.call(actor,slot));
        }
        return original.call(actor,slot);
    }
}
