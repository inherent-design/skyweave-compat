/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweaveprison.world.StationUse;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class StationPacketMixin {
    @WrapOperation(method={"handleContainerClick","handlePlaceRecipe","handleContainerButtonClick"},
            at=@At(value="INVOKE",target="Lnet/minecraft/world/inventory/AbstractContainerMenu;stillValid(Lnet/minecraft/world/entity/player/Player;)Z"),
            require=3,allow=3)
    private boolean prison$allowPacket(AbstractContainerMenu menu,Player actor,Operation<Boolean> original) {
        return StationUse.permits(menu,actor) && original.call(menu,actor);
    }

    @WrapOperation(method="handleRenameItem",
            at=@At(value="INVOKE",target="Lnet/minecraft/world/inventory/AnvilMenu;stillValid(Lnet/minecraft/world/entity/player/Player;)Z"),
            require=1,allow=1)
    private boolean prison$allowRename(AnvilMenu menu,Player actor,Operation<Boolean> original) {
        return StationUse.permits(menu,actor) && original.call(menu,actor);
    }
}
