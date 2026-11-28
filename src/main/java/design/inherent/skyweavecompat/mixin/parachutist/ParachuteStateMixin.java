/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.diggydwarff.parachutist.ParachuteState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Retires canopy gameplay without deleting saved equipment or interfering with native wing roll. */
@Mixin(value = ParachuteState.class, remap = false)
public abstract class ParachuteStateMixin {
    @Inject(method = "equipped", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private static void skyweave$noCanopyEquipment(Player player, CallbackInfoReturnable<ItemStack> callback) {
        callback.setReturnValue(ItemStack.EMPTY);
    }

    @Inject(method = "deployed", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private static void skyweave$noCanopyState(Player player, CallbackInfoReturnable<Boolean> callback) {
        callback.setReturnValue(false);
    }

    @Inject(method = "toggle", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private static void skyweave$noCanopyToggle(ServerPlayer player, CallbackInfo callback) {
        callback.cancel();
    }

    @ModifyVariable(method = {"set", "applyClientState"}, at = @At("HEAD"), argsOnly = true,
            ordinal = 0, require = 2, allow = 2)
    private static boolean skyweave$noCanopyActivation(boolean requested) {
        return false;
    }
}
