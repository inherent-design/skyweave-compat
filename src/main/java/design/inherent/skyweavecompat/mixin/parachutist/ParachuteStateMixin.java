/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.diggydwarff.parachutist.ParachuteState;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import design.inherent.skyweavecompat.parachutist.CanopySources;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Native canopy state and movement, with one authoritative source per deployment. */
@Mixin(value = ParachuteState.class, remap = false)
public abstract class ParachuteStateMixin {
    @ModifyReturnValue(method = "invalidEnvironment", at = @At("RETURN"), require = 1, allow = 1)
    private static boolean skyweave$climbing(boolean original, Player player) {
        return original || player.onClimbable();
    }
    @Inject(method = "equipped", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private static void skyweave$equipment(Player player, CallbackInfoReturnable<ItemStack> callback) {
        callback.setReturnValue(CanopySources.equipped(player));
    }
    @WrapMethod(method = "set")
    private static void skyweave$source(ServerPlayer player, boolean open, Operation<Void> original) {
        if (open && !ParachuteState.deployed(player) && !CanopySources.begin(player)) return;
        try { original.call(player, open); }
        finally {
            if (!ParachuteState.deployed(player) && ((CanopySources.Owner)player).skyweave$canopyBinding() != null)
                CanopySources.end(player);
        }
    }
}
