/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.FishingStatWitness;
import net.minecraft.stats.Stat;
import net.minecraft.stats.StatsCounter;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(StatsCounter.class)
abstract class FishingStatWitnessMixin {
    @Inject(method = "increment", at = @At("HEAD"), require = 1, allow = 1)
    private void before(Player player, Stat<?> stat, int amount, CallbackInfo callback) {
        FishingStatWitness.observe(player, stat, amount, (StatsCounter) (Object) this, "before_original_increment");
    }

    @Inject(method = "increment", at = @At("RETURN"), require = 1, allow = 1)
    private void after(Player player, Stat<?> stat, int amount, CallbackInfo callback) {
        FishingStatWitness.observe(player, stat, amount, (StatsCounter) (Object) this, "after_original_increment");
    }
}
