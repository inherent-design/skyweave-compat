/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import design.inherent.skyweavecompat.clientprobe.CampfireSmokeReview;
import design.inherent.skyweavecompat.clientprobe.CampfireCookingReview;
import java.util.Queue;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.particle.ParticleEngine;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value=ParticleEngine.class,remap=false)
abstract class CampfireParticleQueueWitnessMixin {
    @Shadow @Final private Queue<Particle> particlesToAdd;
    @Inject(method="add",at=@At("RETURN"),require=1)
    private void added(Particle particle,CallbackInfo ci){if(CampfireSmokeReview.observing())CampfireSmokeReview.particle(particle,particlesToAdd.contains(particle));CampfireCookingReview.particle(particle,particlesToAdd.contains(particle));}
    @Inject(method="makeParticle",at=@At("RETURN"),require=1)
    private <T extends ParticleOptions> void created(T options,double x,double y,double z,double vx,double vy,double vz,CallbackInfoReturnable<Particle> cir){CampfireCookingReview.created(cir.getReturnValue(),options);}
}
