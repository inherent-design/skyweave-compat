/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.diggydwarff.parachutist.WingsuitItem;
import com.diggydwarff.parachutist.WingsuitState;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.CommonHooks;
import org.spongepowered.asm.mixin.Mixin;

/** Report only an actual completed wingsuit equip; native accessory routing and preferences stay in charge. */
@Mixin(CommonHooks.class)
public abstract class WingsuitUseResultMixin {
    @WrapMethod(method = "onItemRightClick", require = 1, allow = 1)
    private static InteractionResult skyweave$completedBodyEquip(Player player, InteractionHand hand,
            Operation<InteractionResult> original) {
        var held = player.getItemInHand(hand);
        if (!(held.getItem() instanceof WingsuitItem)) return original.call(player, hand);
        var expected = held.copy();
        var before = WingsuitState.equipped(player);
        var result = original.call(player, hand);
        if (result != null) return result;
        var after = WingsuitState.equipped(player);
        return after != before && !after.isEmpty() && ItemStack.matches(after, expected)
                ? InteractionResult.sidedSuccess(player.level().isClientSide) : null;
    }
}
