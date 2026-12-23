/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweaveprison.world.StationUse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(AbstractContainerMenu.class)
abstract class StationMenuMixin implements StationUse.BoundMenu {
    @Unique private StationUse prison$use;

    @Override public StationUse prison$station() { return prison$use; }
    @Override public void prison$bind(StationUse station) { prison$use=station; }

    @WrapMethod(method="clicked")
    private void prison$click(int slot,int button,ClickType type,Player actor,Operation<Void> original) {
        var menu=(AbstractContainerMenu)(Object)this;
        if (prison$use!=null) {
            if (!StationUse.mayAct(menu,actor)) return;
            if (menu instanceof AnvilMenu && slot==2) {
                prison$use.anvilClick(()->original.call(slot,button,type,actor));
                return;
            }
        }
        original.call(slot,button,type,actor);
    }
}
