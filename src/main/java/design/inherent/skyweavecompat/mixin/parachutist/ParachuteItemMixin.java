/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.diggydwarff.parachutist.ParachuteItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ParachuteItem.class, remap = false)
public abstract class ParachuteItemMixin {
    @Inject(method = "use", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void skyweave$retainRetiredCanopy(Level level, Player player, InteractionHand hand,
            CallbackInfoReturnable<InteractionResultHolder<ItemStack>> callback) {
        callback.setReturnValue(InteractionResultHolder.fail(player.getItemInHand(hand)));
    }
}
