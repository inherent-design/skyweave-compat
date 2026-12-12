/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.wdiscute.starcatcher.fish.FishProperties;
import design.inherent.skyweavecompat.clientprobe.FishingStatWitness;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.wdiscute.starcatcher.compat.FTBTeamsCompat", remap = false)
abstract class FishingTeamWitnessMixin {
    @Inject(method = "awardToTeam", at = @At("HEAD"), require = 1, allow = 1)
    private static void before(Player player, FishProperties profile, ResourceLocation key, int ticks, CallbackInfo ci) {
        FishingStatWitness.beginTeam(player);
    }
    @Inject(method = "awardToTeam", at = @At("RETURN"), require = 1, allow = 1)
    private static void after(Player player, FishProperties profile, ResourceLocation key, int ticks, CallbackInfo ci) {
        FishingStatWitness.endTeam(player);
    }
}
