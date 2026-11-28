/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.wingsuit;

import design.inherent.skyweavecompat.probe.RopeSessionProbe;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.CommonHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Observe the final original dispatcher result without changing it. */
@Mixin(value=CommonHooks.class,remap=false)
public abstract class RopeFallResultTraceMixin {
    @Inject(method="onLivingFall",at=@At("RETURN"),require=1,allow=1)
    private static void skyweave$result(LivingEntity actor,float distance,float multiplier,CallbackInfoReturnable<float[]> callback) {
        RopeSessionProbe.fallResult(actor,distance,multiplier,callback.getReturnValue());
    }
}
