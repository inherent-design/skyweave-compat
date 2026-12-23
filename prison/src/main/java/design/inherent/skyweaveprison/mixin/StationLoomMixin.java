/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.mixin;

import design.inherent.skyweaveprison.world.StationUse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.LoomMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LoomMenu.class)
abstract class StationLoomMixin {
    @Inject(method="clickMenuButton(Lnet/minecraft/world/entity/player/Player;I)Z",
            at=@At("HEAD"),cancellable=true,require=1,allow=1)
    private void prison$pattern(Player actor,int pattern,CallbackInfoReturnable<Boolean> result) {
        if (!StationUse.mayAct((AbstractContainerMenu)(Object)this,actor)) result.setReturnValue(false);
    }
}
