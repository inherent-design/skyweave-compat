/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.diggydwarff.parachutist.WingsuitRig;
import net.minecraft.world.item.ItemStack;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import com.diggydwarff.parachutist.WingsuitItem;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;

@Mixin(value = WingsuitRig.class, remap = false)
public abstract class WingsuitRigMixin {
    @Inject(method = "tooltip", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private static void skyweave$storedRigInformation(ItemStack suit, List<Component> lines, CallbackInfo callback) {
        if (!(suit.getItem() instanceof WingsuitItem)) return;
        var stored = WingsuitRig.parachute(suit);
        if (!stored.isEmpty()) {
            lines.add(Component.translatable("skyweave_compat.parachutist.stored_canopy", stored.getHoverName()).withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("skyweave_compat.parachutist.recover_canopy").withStyle(ChatFormatting.DARK_GRAY));
        } else lines.add(Component.translatable("skyweave_compat.parachutist.craft_rig").withStyle(ChatFormatting.DARK_GRAY));
        lines.add(Component.translatable("skyweave_compat.parachutist.repair_wingsuit").withStyle(ChatFormatting.DARK_GRAY));
        callback.cancel();
    }
}
