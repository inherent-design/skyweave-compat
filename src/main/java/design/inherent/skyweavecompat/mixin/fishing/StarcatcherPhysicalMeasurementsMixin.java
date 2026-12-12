package design.inherent.skyweavecompat.mixin.fishing;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.pockyl.handson_fishing.compat.LandedCatch;
import com.wdiscute.starcatcher.data.CaughtFishInfo;
import com.wdiscute.starcatcher.fish.Rarity;
import design.inherent.skyweavecompat.fishing.PhysicalMeasurements;
import design.inherent.skyweavecompat.fishing.FishSpecimens;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Change only physical fields before native bucket copying. The original grade and rarity remain untouched. */
@Mixin(targets = "com.pockyl.handson_fishing.compat.starcatcher.StarcatcherBridge", remap = false)
abstract class StarcatcherPhysicalMeasurementsMixin {
    @Unique
    private static Rarity skyweave$baseRarity(design.inherent.skyweavecompat.fishing.FishSpecimen value, Rarity fallback) {
        try { return Rarity.valueOf(value.baseRarity()); }
        catch (IllegalArgumentException unavailable) { return fallback; }
    }
    @WrapOperation(method = "landed", at = @At(value = "INVOKE", target =
            "Lcom/pockyl/handson_fishing/compat/starcatcher/StarcatcherBridge;golden(Lcom/wdiscute/starcatcher/fish/FishProperties;Lnet/minecraft/world/entity/player/Player;Lcom/pockyl/handson_fishing/compat/CatchEffects;Z)Z"), require = 1, allow = 1)
    private static boolean skyweave$noSecondGoldenRoll(com.wdiscute.starcatcher.fish.FishProperties profile,
            net.minecraft.world.entity.player.Player player, com.pockyl.handson_fishing.compat.CatchEffects effects,
            boolean perfect, Operation<Boolean> original, @Local(argsOnly = true, ordinal = 1) ItemStack fish) {
        if (FishSpecimens.read(fish).isPresent() && com.pockyl.handson_fishing.angler.Catches.again(fish)) return false;
        return original.call(profile, player, effects, perfect);
    }
    @Inject(method = "bucketed", at = @At("RETURN"), require = 1)
    private static void skyweave$bucketBody(com.wdiscute.starcatcher.fish.FishProperties profile, ItemStack fish,
            CallbackInfoReturnable<ItemStack> ci) {
        var bucket = ci.getReturnValue();
        if (bucket != null && !bucket.isEmpty()) FishSpecimens.read(fish).ifPresent(value -> {
            FishSpecimens.write(bucket, value);
            net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA, bucket, tag -> {
                tag.put(FishSpecimens.ENTITY_KEY, FishSpecimens.encode(value));
                if (com.pockyl.handson_fishing.angler.Catches.again(fish)) tag.putBoolean("skyweave_compat_fish_released", true);
            });
        });
    }
    @WrapMethod(method = "landed")
    private static LandedCatch skyweave$landingScope(ServerPlayer player, ItemStack rod, ItemStack fish, Vec3 at,
            int ticks, boolean perfect, boolean first, Operation<LandedCatch> original) {
        PhysicalMeasurements.prepare(player, fish);
        var previous = PhysicalMeasurements.beginLanding(fish);
        try { return original.call(player, rod, fish, at, ticks, perfect, first); }
        finally { PhysicalMeasurements.endLanding(previous); PhysicalMeasurements.finish(fish); }
    }

    @WrapOperation(method = "landed", at = @At(value = "NEW", target = "(FFFLcom/wdiscute/starcatcher/fish/Rarity;)Lcom/wdiscute/starcatcher/data/CaughtFishInfo;"), require = 1, allow = 1)
    private static CaughtFishInfo skyweave$physicalFields(float size, float mass, float grade, Rarity rarity,
            Operation<CaughtFishInfo> original, @Local(argsOnly = true, ordinal = 1) ItemStack fish,
            @Local(argsOnly = true, ordinal = 1) boolean first) {
        var prepared = PhysicalMeasurements.pending(fish);
        if (prepared == null) return original.call(size, mass, grade, rarity);
        var estimate = prepared.estimate();
        var snapshot = FishSpecimens.read(fish);
        if (snapshot.isEmpty() && com.wdiscute.starcatcher.registry.SCDataComponents.has(fish,
                com.wdiscute.starcatcher.registry.SCDataComponents.CAUGHT_FISH_INFO)) {
            var legacy = com.wdiscute.starcatcher.registry.SCDataComponents.get(fish,
                    com.wdiscute.starcatcher.registry.SCDataComponents.CAUGHT_FISH_INFO);
            return original.call((float) estimate.sizeCm(), (float) estimate.massGrams(), legacy.percentile(), legacy.rarity());
        }
        if (snapshot.isPresent()) {
            boolean golden = first && !com.pockyl.handson_fishing.angler.Catches.again(fish) ? rarity == Rarity.GOLDEN : snapshot.get().golden();
            if (snapshot.get().golden() != golden) FishSpecimens.write(fish, snapshot.get().golden(golden));
            rarity = golden ? Rarity.GOLDEN : skyweave$baseRarity(snapshot.get(), rarity);
        }
        var result = original.call((float) estimate.sizeCm(), (float) estimate.massGrams(),
                snapshot.map(value -> value.rewardGrade()).orElse(grade), rarity);
        PhysicalMeasurements.mark(fish, prepared);return result;
    }

    @WrapOperation(method = "landed", at = @At(value = "INVOKE",
            target = "Lcom/pockyl/handson_fishing/compat/starcatcher/StarcatcherBridge;percentile(Lcom/wdiscute/starcatcher/fish/SizeAndWeight;F)F"), require = 1, allow = 1)
    private static float skyweave$rankProjection(com.wdiscute.starcatcher.fish.SizeAndWeight profile, float mass,
            Operation<Float> original, @Local(argsOnly = true, ordinal = 1) ItemStack fish) {
        if (FishSpecimens.read(fish).isEmpty() && PhysicalMeasurements.pending(fish) != null
                && com.wdiscute.starcatcher.registry.SCDataComponents.has(fish,
                        com.wdiscute.starcatcher.registry.SCDataComponents.CAUGHT_FISH_INFO))
            return com.wdiscute.starcatcher.registry.SCDataComponents.get(fish,
                    com.wdiscute.starcatcher.registry.SCDataComponents.CAUGHT_FISH_INFO).percentile();
        return FishSpecimens.read(fish).map(value -> value.rewardGrade()).orElseGet(() -> original.call(profile, mass));
    }

    // Native unweighed catches skip the component constructor but still reach this normal-fish ledger.
    // Reuse its original grade/golden decision; do not assign a synthetic handling weight or reroll.
    @WrapOperation(method = "landed", at = @At(value = "INVOKE", target = "Lcom/wdiscute/starcatcher/data/FishCaughtCounter;awardFishCaughtCounter(Lcom/wdiscute/starcatcher/fish/FishProperties;Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/world/entity/player/Player;IFZZZZ)V", ordinal = 1), require = 1, allow = 1)
    private static void skyweave$masslessMetadata(com.wdiscute.starcatcher.fish.FishProperties profile,
            net.minecraft.resources.ResourceLocation key, net.minecraft.world.entity.player.Player player,
            int ticks, float grade, boolean perfect, boolean caught, boolean golden, boolean update,
            Operation<Void> original, @Local(argsOnly = true, ordinal = 1) ItemStack fish,
            @Local(argsOnly = true, ordinal = 1) boolean first) {
        var prepared = PhysicalMeasurements.pending(fish);
        var snapshot = FishSpecimens.read(fish);
        if (snapshot.isPresent()) {
            grade = snapshot.get().rewardGrade();
            if (first && !com.pockyl.handson_fishing.angler.Catches.again(fish) && snapshot.get().golden() != golden) FishSpecimens.write(fish, snapshot.get().golden(golden));
        }
        if (prepared != null && prepared.estimate().massGrams() == 0
                && com.pockyl.handson_fishing.angler.Catches.weight(fish) <= 0
                && profile.catchInfo().fishEntryType() == com.wdiscute.starcatcher.fish.CatchInfo.FishEntryType.FISH
                && profile.hasGuideEntry() && com.wdiscute.starcatcher.SCConfig.SAVE_DATA_TO_ITEMS.get()
                && !com.wdiscute.starcatcher.registry.SCDataComponents.has(fish,
                        com.wdiscute.starcatcher.registry.SCDataComponents.CAUGHT_FISH_INFO)) {
            com.wdiscute.starcatcher.registry.SCDataComponents.set(fish,
                    com.wdiscute.starcatcher.registry.SCDataComponents.CAUGHT_FISH_INFO,
                    new CaughtFishInfo((float) prepared.estimate().sizeCm(), 0, grade,
                            (first && !com.pockyl.handson_fishing.angler.Catches.again(fish) ? golden : snapshot.map(value -> value.golden()).orElse(golden))
                                    ? Rarity.GOLDEN : snapshot.map(value -> skyweave$baseRarity(value, profile.rarity())).orElse(profile.rarity())));
            PhysicalMeasurements.mark(fish, prepared);
        }
        original.call(profile, key, player, ticks, grade, perfect, caught, golden, update);
    }

    @WrapOperation(method = "landed", at = @At(value = "INVOKE",
            target = "Lcom/wdiscute/starcatcher/tournament/TournamentHandler;addScore(Lnet/minecraft/world/entity/player/Player;Lcom/wdiscute/starcatcher/fish/FishProperties;ZF)V", ordinal = 1), require = 1, allow = 1)
    private static void skyweave$scoreRank(net.minecraft.world.entity.player.Player player, com.wdiscute.starcatcher.fish.FishProperties profile,
            boolean perfect, float grade, Operation<Void> original, @Local(argsOnly = true, ordinal = 1) ItemStack fish) {
        var specimen = FishSpecimens.read(fish);
        float score = specimen.map(value -> value.rewardGrade()).orElse(grade);
        if (specimen.isPresent() && player instanceof ServerPlayer server) {
            var tournament = com.wdiscute.starcatcher.tournament.TournamentHandler.getActiveTournamentOrNull(player.getUUID());
            if (tournament != null && tournament.startTimeEpoch < design.inherent.skyweavecompat.fishing.FishModelEpochs.activated(server, specimen.get().profileHash())) {
                double nativeRounded = (float) (Math.round(specimen.get().challengeWeight() * 100) / 100.);
                score = nativeRounded > 0 ? StarcatcherMeasurementsAccess.skyweave$grade(profile.sizeWeight(), (float) (nativeRounded * 453.59237)) : 50;
            }
        }
        original.call(player, profile, perfect, score);
    }

}
