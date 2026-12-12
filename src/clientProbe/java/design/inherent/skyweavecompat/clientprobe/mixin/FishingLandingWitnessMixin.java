/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.pockyl.handson_fishing.compat.LandedCatch;
import design.inherent.skyweavecompat.clientprobe.FishingStatWitness;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Observe the native already-counted handoff and its identity exclusion without changing either. */
@Mixin(targets = "com.pockyl.handson_fishing.tackle.Landing", remap = false)
abstract class FishingLandingWitnessMixin {
    @WrapOperation(method = "land", at = @At(value = "INVOKE", target =
            "Lcom/pockyl/handson_fishing/compat/Starcatcher;landed(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/phys/Vec3;IZZ)Lcom/pockyl/handson_fishing/compat/LandedCatch;"), require = 1, allow = 1)
    private static LandedCatch handoff(ServerPlayer player, ItemStack rod, ItemStack fish, Vec3 at,
            int ticks, boolean perfect, boolean first, Operation<LandedCatch> original) {
        var row = FishingStatWitness.beginHandoff(player, fish);
        try {
            var result = original.call(player, rod, fish, at, ticks, perfect, first);
            FishingStatWitness.endHandoff(row, player, result, null); return result;
        } catch (RuntimeException | Error failure) {
            FishingStatWitness.endHandoff(row, player, null, failure); throw failure;
        }
    }

    @WrapOperation(method = "land", at = @At(value = "INVOKE", target =
            "Lcom/pockyl/handson_fishing/tackle/Landing;give(Lnet/minecraft/world/entity/player/Player;Ljava/util/List;Ljava/util/List;Lnet/minecraft/util/RandomSource;)V"), require = 1, allow = 1)
    private static void give(Player player, List<ItemStack> fish, List<ItemStack> counted,
            RandomSource random, Operation<Void> original) {
        var row = FishingStatWitness.beginGive(player, fish, counted); boolean returned = false;
        try { original.call(player, fish, counted, random); returned = true; }
        finally { FishingStatWitness.endGive(row, player, returned); }
    }
}
