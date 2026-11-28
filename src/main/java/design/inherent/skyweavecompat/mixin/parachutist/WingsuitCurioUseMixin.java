/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.theillusivec4.curios.api.SlotContext;

/** The bridge's preliminary query has no slot; actual native admission still chooses Body. */
@Mixin(targets = "com.diggydwarff.parachutist.CuriosCompat$2", remap = false)
public abstract class WingsuitCurioUseMixin {
    @Inject(method = "canEquipFromUse", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void skyweave$contextFreeUseQuery(SlotContext context, net.minecraft.world.item.ItemStack stack,
            CallbackInfoReturnable<Boolean> callback) {
        if (context == null) callback.setReturnValue(true);
    }
}
