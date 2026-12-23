/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.mixin;

import design.inherent.skyweaveprison.PrisonContent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.projectile.ThrownPotion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Water bottles edit the hit block and its neighbours without a player
 * break or placement event. Keep the impact and entity effects native. */
@Mixin(ThrownPotion.class)
abstract class PotionBoundaryMixin {
    @Inject(method="dowseFire(Lnet/minecraft/core/BlockPos;)V",at=@At("HEAD"),cancellable=true,require=1)
    private void prison$keepFixturesLit(BlockPos pos,CallbackInfo result) {
        var potion=(ThrownPotion)(Object)this;
        if (PrisonContent.active() && potion.level().dimension().equals(PrisonContent.DIMENSION)) result.cancel();
    }
}
