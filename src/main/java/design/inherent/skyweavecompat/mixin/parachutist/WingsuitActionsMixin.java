/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import design.inherent.skyweavecompat.parachutist.WingsuitActions;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CommonHooks.class)
public abstract class WingsuitActionsMixin {
    @ModifyReturnValue(method = "onRightClickBlock", at = @At("RETURN"), require = 1, allow = 1)
    private static PlayerInteractEvent.RightClickBlock skyweave$block(PlayerInteractEvent.RightClickBlock event) { return WingsuitActions.block(event); }
    @ModifyReturnValue(method = "onItemRightClick", at = @At("RETURN"), require = 1, allow = 1)
    private static InteractionResult skyweave$item(InteractionResult result, Player player, InteractionHand hand) { return WingsuitActions.result(player, result); }
    @ModifyReturnValue(method = "onInteractEntity", at = @At("RETURN"), require = 1, allow = 1)
    private static InteractionResult skyweave$entity(InteractionResult result, Player player, Entity target, InteractionHand hand) { return WingsuitActions.result(player, result); }
    @ModifyReturnValue(method = "onInteractEntityAt(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;", at = @At("RETURN"), require = 1, allow = 1)
    private static InteractionResult skyweave$entityAt(InteractionResult result, Player player, Entity target, Vec3 position, InteractionHand hand) { return WingsuitActions.result(player, result); }
}
