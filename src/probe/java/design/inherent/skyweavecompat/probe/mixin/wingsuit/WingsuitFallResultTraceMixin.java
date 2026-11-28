/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.wingsuit;

import design.inherent.skyweavecompat.probe.WingsuitSessionProbe;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.CommonHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Observe the original event dispatcher result after every listener; return it unchanged. */
@Mixin(value = CommonHooks.class, remap = false)
public abstract class WingsuitFallResultTraceMixin {
    @Inject(method = "onLivingFall", at = @At("RETURN"), require = 1, allow = 1)
    private static void skyweave$finalFallResult(LivingEntity actor, float distance, float multiplier,
            CallbackInfoReturnable<float[]> callback) {
        WingsuitSessionProbe.fallResult(actor, distance, multiplier, callback.getReturnValue());
    }
}
