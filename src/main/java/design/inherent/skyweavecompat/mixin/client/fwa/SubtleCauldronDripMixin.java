/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client.fwa;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import design.inherent.skyweavecompat.client.fwa.CauldronRipples;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.client.particle.DripParticle", priority = 1500, remap = false)
abstract class SubtleCauldronDripMixin {
    // The first native call creates evaporation steam. Only the second creates the ripple.
    @WrapOperation(method = "@skyweave:subtlecauldron(drip)", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"),
            require = 1, allow = 1)
    private void skyweave$source(ClientLevel level, ParticleOptions options, double x, double y, double z,
            double dx, double dy, double dz, Operation<Void> original, @Local BlockPos pos, @Local BlockState state) {
        CauldronRipples.spawn(level, pos, state, () -> original.call(level, options, x, y, z, dx, dy, dz));
    }
}
