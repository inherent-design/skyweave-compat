/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client.fwa;

import design.inherent.skyweavecompat.client.fwa.CauldronRipples;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "einstein.subtle_effects.particle.RippleParticle$Provider", remap = false)
abstract class SubtleCauldronRippleProviderMixin {
    @Inject(method = "createParticle(Leinstein/subtle_effects/particle/option/RippleParticleOptions;Lnet/minecraft/client/multiplayer/ClientLevel;DDDDDD)Lnet/minecraft/client/particle/Particle;",
            at = @At("RETURN"), require = 1, allow = 1)
    private void skyweave$bind(@Coerce Object options, ClientLevel level, double x, double y, double z,
            double dx, double dy, double dz, CallbackInfoReturnable<Particle> cir) {
        CauldronRipples.bind(cir.getReturnValue(), level);
    }
}
