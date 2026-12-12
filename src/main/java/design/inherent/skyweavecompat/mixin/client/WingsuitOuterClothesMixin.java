/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client;

import com.diggydwarff.parachutist.WingsuitState;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.client.WingsuitSkinCoverage;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Native per-player setup resets these visibility decisions on every render. */
@Mixin(PlayerRenderer.class)
abstract class WingsuitOuterClothesMixin {
    @WrapOperation(method = "setModelProperties", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/AbstractClientPlayer;isModelPartShown(Lnet/minecraft/world/entity/player/PlayerModelPart;)Z"),
            require = 6, allow = 6)
    private boolean skyweave$coveredClothes(AbstractClientPlayer player, PlayerModelPart part,
            Operation<Boolean> original) {
        boolean visible = original.call(player, part);
        return WingsuitSkinCoverage.visible(visible, part, visible && !WingsuitState.equipped(player).isEmpty());
    }
}
